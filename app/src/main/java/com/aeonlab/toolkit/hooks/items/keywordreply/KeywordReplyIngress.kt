package com.aeonlab.toolkit.hooks.items.keywordreply

import org.json.JSONArray
import org.json.JSONObject
import java.util.Properties

/** 只消费 message 新增事件。配置重载/功能关闭由持有者 invalidate，不订阅第二个消息来源。 */
internal class KeywordReplyIngress(
    private val engine: KeywordReplyRuleEngine,
    private val clock: () -> Long,
    private val account: () -> String,
    private val enabled: () -> Boolean,
    private val diagnostic: (String) -> Unit = {}
) {
    data class Event(val insert: Boolean, val incoming: Boolean, val text: Boolean,
        val system: Boolean, val msgId: Long, val serverId: Long, val createTime: Long,
        val input: KeywordReplyPolicy.Input)
    enum class Result { IGNORED, DUPLICATE, SUBMITTED, NO_MATCH, MATCH_FAILED }
    private val startedAt = clock()
    private val seen = HashMap<String, Long>()
    private val lock = Any()
    private var observedAccount = ""
    private var generation = 0L

    fun receive(event: Event, config: Properties, rules: JSONArray, day: () -> String,
                selfNames: List<String>, liveInput: () -> KeywordReplyPolicy.Input,
                send: (JSONObject, () -> Boolean) -> Boolean,
                onMatchedSendFailure: () -> Unit = {}): Result {
        val currentAccount = account()
        if (!enabled() || currentAccount.isBlank() || event.input.account != currentAccount ||
            !event.insert || !event.incoming || !event.text || event.system) return Result.IGNORED
        val time = if (event.createTime in 1 until 100_000_000_000L) event.createTime * 1000L else event.createTime
        val now = clock()
        val rejected = when {
            time < startedAt -> "消息早于运行端启动"
            time > now + 5000L -> "消息时间超前"
            now - time > 30_000L -> "消息已过期"
            event.msgId <= 0L && event.serverId <= 0L -> "消息缺少稳定ID"
            else -> null
        }
        if (rejected != null) { diagnostic(rejected); return Result.IGNORED }
        val snapshot = Properties().apply { putAll(config) }
        val entered: Long
        synchronized(lock) {
            if (observedAccount != currentAccount) {
                observedAccount = currentAccount
                generation++
                seen.clear()
                engine.invalidate()
            }
            seen.entries.removeAll { now - it.value > 35_000L }
            val ids = listOfNotNull(event.msgId.takeIf { it > 0L }?.let { "local:$it" },
                event.serverId.takeIf { it > 0L }?.let { "server:$it" })
                .map { "$currentAccount|${event.input.talker}|$it" }
            if (ids.any(seen::containsKey)) {
                if (seen.size + ids.size <= 4096) ids.forEach { seen[it] = now }
                return Result.DUPLICATE
            }
            // 超量时拒绝本条，不能淘汰仍有效 ID 后重复发送。
            if (seen.size + ids.size > 4096) return Result.IGNORED
            ids.forEach { seen[it] = now }
            entered = generation
        }
        val valid = {
            enabled() && account() == currentAccount && synchronized(lock) { generation == entered } &&
                KeywordReplyPolicy.deny(snapshot, liveInput()) == null
        }
        val decision = engine.submit(snapshot, rules, event.input, day, selfNames, valid) { rule, current ->
            val sent = send(rule, current)
            if (!sent && current()) runCatching(onMatchedSendFailure)
            sent
        }
        diagnostic("规则决策=$decision")
        return when (decision) {
            KeywordReplyRuleEngine.Decision.NO_MATCH -> Result.NO_MATCH
            KeywordReplyRuleEngine.Decision.QUEUED -> Result.SUBMITTED
            KeywordReplyRuleEngine.Decision.DENIED -> Result.IGNORED
            KeywordReplyRuleEngine.Decision.COOLING -> Result.SUBMITTED
            KeywordReplyRuleEngine.Decision.SATURATED, KeywordReplyRuleEngine.Decision.CLOSED -> Result.MATCH_FAILED
        }
    }

    fun invalidate() {
        synchronized(lock) { generation++ }
        engine.invalidate()
    }
}
