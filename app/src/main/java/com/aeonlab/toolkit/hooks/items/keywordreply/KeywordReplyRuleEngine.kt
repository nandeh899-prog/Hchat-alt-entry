package com.aeonlab.toolkit.hooks.items.keywordreply

import org.json.JSONArray
import org.json.JSONObject
import java.util.Properties
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

/** 原生规则调度内核。只接受权威入口提供的消息；发送与每日计数由宿主注入。 */
internal class KeywordReplyRuleEngine(
    private val clock: () -> Long,
    private val dailyCount: (String) -> Int,
    private val bumpDaily: (String) -> Unit,
    private val error: (Throwable) -> Unit,
    private val choose: (Int) -> Int = { Random.nextInt(it) }
) : AutoCloseable {
    enum class Decision { QUEUED, DENIED, NO_MATCH, COOLING, SATURATED, CLOSED }
    private val generation = AtomicLong()
    private val cooldowns = HashMap<String, Long>()
    private val stateLock = Any()
    @Volatile private var closed = false
    // 一个执行中 + 十九个排队任务，共二十个；全局串行，避免每日限额竞争。
    private val executor = ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS,
        ArrayBlockingQueue(19), { work -> Thread(work, "AeonLab-KeywordReply").apply { isDaemon = true } },
        ThreadPoolExecutor.AbortPolicy())

    fun submit(
        properties: Properties, rules: JSONArray, message: KeywordReplyPolicy.Input,
        day: () -> String, selfNames: List<String> = emptyList(), valid: () -> Boolean,
        send: (JSONObject, () -> Boolean) -> Boolean
    ): Decision {
        val entered = generation.get()
        if (closed) return Decision.CLOSED
        // 隔离调用方后续修改，排队任务使用同一份入队快照。
        val config = Properties().apply { putAll(properties) }
        if (config.getProperty("kr_rules_master").equals("false", true)) return Decision.NO_MATCH
        if (!valid() || KeywordReplyPolicy.deny(config, message.copy(dailyCount = dailyCount("${message.account}|${day()}"))) != null) return Decision.DENIED
        val candidates = (0 until rules.length()).map { JSONObject(rules.getJSONObject(it).toString()) }
            .filter { KeywordReplyPolicy.matches(it, message.content, selfNames) }
        if (candidates.isEmpty()) return Decision.NO_MATCH
        val ready = synchronized(stateLock) { candidates.filterNot { cooling(it, message.account) } }
        if (ready.isEmpty()) return Decision.COOLING
        // 真正选取与复查冷却在串行执行时进行；入队不消耗限额或冷却。
        return try {
            executor.execute {
                val current = { !closed && generation.get() == entered && valid() && !Thread.currentThread().isInterrupted }
                try {
                    if (current() && KeywordReplyPolicy.deny(config, message.copy(dailyCount = dailyCount("${message.account}|${day()}"))) == null) {
                        val eligible = synchronized(stateLock) { candidates.filterNot { cooling(it, message.account) } }
                        if (eligible.isNotEmpty()) {
                            val rule = eligible[choose(eligible.size).also { require(it in eligible.indices) }]
                            if (current() && send(rule, current)) {
                                // 已发送结果须记账，即使发送返回期间发生关闭，也不能把副作用当作未发生。
                                synchronized(stateLock) {
                                    val duration = rule.optLong("cooldownSeconds", 0).coerceIn(0, Long.MAX_VALUE / 1000L) * 1000L
                                    if (duration > 0) {
                                        val now = clock()
                                        cooldowns[key(rule, message.account)] = if (now > Long.MAX_VALUE - duration) Long.MAX_VALUE else now + duration
                                    }
                                }
                                if (config.getProperty("kr_max_enable").equals("true", true) &&
                                    (config.getProperty("kr_max_daily", "0").toIntOrNull() ?: 0) > 0) bumpDaily("${message.account}|${day()}")
                            }
                        }
                    }
                } catch (failure: Throwable) { error(failure) }
            }
            Decision.QUEUED
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            if (closed) Decision.CLOSED else Decision.SATURATED
        }
    }

    /** 关闭功能、账号变化或替换配置时使在途结果失效，并清空尚未执行的任务。 */
    fun invalidate() {
        generation.incrementAndGet()
        executor.queue.clear()
    }

    /** 测试/迁移边界使用完成屏障，不能以队列瞬时为空推断已执行完毕。 */
    fun barrier(timeoutSeconds: Long = 10): Boolean {
        val completed = java.util.concurrent.CountDownLatch(1)
        return try {
            executor.execute { completed.countDown() }
            completed.await(timeoutSeconds, TimeUnit.SECONDS)
        } catch (_: java.util.concurrent.RejectedExecutionException) { false }
    }

    override fun close() {
        closed = true
        invalidate()
        executor.shutdownNow()
    }

    private fun key(rule: JSONObject, account: String) = "$account|${rule.getString("id")}"
    private fun cooling(rule: JSONObject, account: String): Boolean =
        (cooldowns[key(rule, account)] ?: Long.MIN_VALUE) > clock()
}
