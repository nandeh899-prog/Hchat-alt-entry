package com.aeonlab.toolkit.hooks.items.keywordreply

import android.app.ActivityManager
import android.content.Context
import com.aeonlab.toolkit.hooks.api.core.WeChatApis
import com.aeonlab.toolkit.hooks.api.message.WeChatMessageChangeApi
import com.aeonlab.toolkit.hooks.api.model.WeChatMessage
import com.aeonlab.toolkit.preferences.AeonLabStorage
import com.aeonlab.toolkit.utils.HLog
import org.json.JSONObject
import java.util.Calendar
import java.util.Properties
import java.util.concurrent.atomic.AtomicBoolean

/** 待切换的规则运行端；只允许在旧引擎卸载、完整配置通过激活检查后创建并 install。 */
internal class KeywordReplyNativeRuntime(
    context: Context, snapshot: JSONObject, private val enabled: () -> Boolean,
    private val botFactory: ((Context, JSONObject, Properties) -> KeywordReplyBotDispatcher?)? = null,
    // 识图实现由生产入口注入，运行端本身不依赖 Android 图像与网络类，便于 JVM 回归。
    private val visionDescribe: ((String, () -> Boolean) -> String?)? = null,
    private val imageResolve: (WeChatMessage) -> String = { it.imagePath }
) : AutoCloseable {
    init {
        // 候选预检文件不能被调用方误当成已激活配置。
        require(snapshot.optBoolean("activationReady", false)) { "原生配置尚未完成激活检查" }
        val pending = KeywordReplyActivation.issues(snapshot)
        require(pending.isEmpty()) { pending.joinToString("；") }
    }

    private val host = context.applicationContext ?: context
    private val alive = AtomicBoolean(true)
    // 每个阶段/原因每次运行端只记录一次，禁止记录正文、账号标识与接口凭据。
    private val diagnostics = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private fun diagnose(stage: String) {
        if (diagnostics.add(stage)) HLog.i("[AeonLab:KeywordReply] 原生链路: $stage")
    }
    private fun permitted(input: KeywordReplyPolicy.Input): Boolean {
        val denied = KeywordReplyPolicy.deny(config, input.copy(foreground = foreground(), minuteOfDay = minute()))
        if (denied != null) diagnose("权限拒绝=$denied")
        return denied == null
    }
    private val config = Properties().apply {
        val raw = snapshot.getJSONObject("raw")
        raw.keys().forEach { setProperty(it, raw.getString(it)) }
    }
    private val rules = org.json.JSONArray(snapshot.getJSONArray("rules").toString())
    private val counters = AeonLabStorage.preferences(host, "aeonlab_keyword_reply_counts")
    private val engine = KeywordReplyRuleEngine(System::currentTimeMillis,
        { key -> counters.getInt(key, 0) },
        { key -> check(counters.edit().putInt(key, (counters.getInt(key, 0).toLong().coerceAtLeast(0) + 1L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()).commit()) { "每日计数保存失败" } },
        { failure -> HLog.e("[AeonLab:KeywordReply] 规则执行失败", failure) })
    private val ingress = KeywordReplyIngress(engine, System::currentTimeMillis, ::account,
        { alive.get() && enabled() }, ::diagnose)
    // 机器人依赖 AI 传输与音乐服务，由生产入口注入；未注入时保持纯规则运行端。
    private val bot: KeywordReplyBotDispatcher? = if (config.getProperty("kr_bot_enable", "false").equals("true", true)) {
        botFactory?.invoke(host, snapshot, config)
    } else null
    private data class RecentImage(val path: String, val time: Long, val imageMessageId: Long, val sender: String, val message: WeChatMessage)
    private val images = java.util.concurrent.ConcurrentHashMap<Triple<String, String, String>, RecentImage>()
    private val visionQueue = java.util.concurrent.ThreadPoolExecutor(1, 1, 0L,
        java.util.concurrent.TimeUnit.MILLISECONDS, java.util.concurrent.ArrayBlockingQueue<Runnable>(16),
        java.util.concurrent.ThreadFactory { Thread(it, "AeonLab-Vision").apply { isDaemon = true } })
    private var subscription: WeChatMessageChangeApi.Subscription? = null

    @Synchronized fun install(): Boolean {
        if (!alive.get()) return false
        if (subscription != null) return true
        val changes = WeChatApis.message().changes() ?: run { diagnose("消息接口未就绪"); return false }
        changes.install()
        if (!changes.isInstalled) { diagnose("消息监听未安装"); return false }
        subscription = changes.subscribe { change ->
            runCatching {
                diagnose(if (change.isInsert) "收到新增事件" else "收到非新增事件")
                if (change.isInsert && alive.get() && enabled()) {
                    val message = change.message
                    if (message == null) diagnose("新增事件未解析出消息") else onMessage(message)
                }
            }.onFailure { HLog.e("[AeonLab:KeywordReply] 原生消息处理失败", it) }
        }
        diagnose("订阅完成 rules=${rules.length()} bot=${bot != null}")
        return subscription != null
    }

    private fun onMessage(message: WeChatMessage) {
        val self = account()
        if (self.isBlank()) { diagnose("账号未就绪"); return }
        if (!message.isIncoming() || message.isSystem()) { diagnose("跳过出站或系统消息"); return }
        if (message.isImage()) {
            if (!KeywordReplyVisionPolicy.enabled(config) || visionDescribe == null || bot == null) return
            val path = imageResolve(message)
            val now = System.currentTimeMillis()
            images.entries.removeIf { now - it.value.time > 120_000L }
            if (images.size >= 64) images.keys.firstOrNull()?.let { images.remove(it) }
            images[Triple(self, message.talker, message.getSendTalker())] = RecentImage(path, now, message.msgId, message.getSendTalker(), message)
            diagnose("图片已缓存待提问")
            return
        }
        if (!message.isText()) { diagnose("跳过非文本消息"); return }
        diagnose("收到入站文本")
        val contacts = WeChatApis.contact().contacts()
        val input = KeywordReplyPolicy.Input(self, message.talker, message.getSendTalker(), message.bodyContent(),
            message.isGroupChat(), message.isAtMe(self), message.isNotifyAll() || message.isAnnounceAll(),
            foreground(), contacts?.isFriend(message.talker), message.getMsgSource(), minute(), 0,
            contacts?.getDisplayName(message.talker).orEmpty(), message.msgId.takeIf { it > 0 } ?: message.msgSvrId)
        val event = KeywordReplyIngress.Event(true, true, true, false, message.msgId, message.msgSvrId,
            message.createTime, input)
        val live = { input.copy(foreground = foreground(), minuteOfDay = minute()).also { permitted(it) } }
        val sender = KeywordReplySender(host, input, config)
        val executor = KeywordReplyRuleExecutor(sender::send,
            { HLog.e("[AeonLab:KeywordReply] 回复内容执行失败", it) })
        val selfNames = listOfNotNull(contacts?.getDisplayName(self), config.getProperty("kr_bot_name"))
        val result = ingress.receive(event, config, rules, ::day, selfNames, live,
            send = { rule, valid -> executor.execute(rule, config, input, valid) },
            onMatchedSendFailure = {
                bot?.receive(input) { alive.get() && enabled() && account() == self && permitted(input) }
            })
        // 无匹配、入队失败或规则发送失败时交给机器人兜底；冷却与限额属于规则命中。
        diagnose("规则入口=$result")
        when (result) {
            KeywordReplyIngress.Result.NO_MATCH, KeywordReplyIngress.Result.MATCH_FAILED -> {
                val recent = images[Triple(self, input.talker, message.getSendTalker())]
                val requested = KeywordReplyVisionPolicy.keywordHit(input.content, config)
                if (recent != null && System.currentTimeMillis() - recent.time in 0L..120_000L &&
                    KeywordReplyVisionPolicy.enabled(config) && visionDescribe != null && requested && permitted(input)) {
                    val imageKey = Triple(self, input.talker, message.getSendTalker())
                    if (!images.remove(imageKey, recent)) return
                    try {
                        visionQueue.execute {
                            val valid = { alive.get() && enabled() && account() == self && permitted(input) }
                            if (valid()) {
                                val description = runCatching {
                                    val imagePath = recent.path.ifBlank { imageResolve(recent.message) }
                                    if (imagePath.isBlank()) {
                                        diagnose("图片本地路径仍未就绪")
                                        if (valid()) images.putIfAbsent(imageKey, recent)
                                        null
                                    } else visionDescribe?.invoke(imagePath, valid)
                                }.onFailure { HLog.e("[AeonLab:KeywordReply] 识图执行失败", it) }.getOrNull()
                                if (valid()) {
                                    val combined = if (description.isNullOrBlank()) input else input.copy(
                                        content = KeywordReplyVisionPolicy.merge(input.content, description))
                                    bot?.receive(combined, valid)
                                }
                            }
                        }
                        return
                    } catch (_: java.util.concurrent.RejectedExecutionException) {
                        if (alive.get()) images.putIfAbsent(imageKey, recent)
                        diagnose("识图队列已满或关闭")
                    }
                }
                if (recent != null && KeywordReplyVisionPolicy.enabled(config) && !requested) diagnose("近期图片存在但文本未命中识图触发词")
                val botResult = bot?.receive(input) { alive.get() && enabled() && account() == self &&
                    permitted(input) }
                diagnose("机器人入口=${botResult ?: "关闭"}")
            }
            else -> Unit
        }
    }

    private fun account() = WeChatApis.contact().account()?.selfWxId().orEmpty()
    private fun minute(): Int = Calendar.getInstance().let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }
    private fun day(): String = java.text.SimpleDateFormat("yyyyMMdd", java.util.Locale.ROOT).format(java.util.Date())
    private fun foreground(): Boolean? = runCatching {
        val process = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(process)
        process.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }.getOrNull()

    internal fun awaitIdle(): Boolean {
        if (!engine.barrier()) return false
        if (!visionQueue.isShutdown) {
            try { visionQueue.submit {}.get(10, java.util.concurrent.TimeUnit.SECONDS) }
            catch (_: Exception) { return false }
        }
        return bot?.awaitIdle() ?: true
    }

    @Synchronized override fun close() {
        alive.set(false)
        subscription?.unsubscribe()
        subscription = null
        visionQueue.shutdownNow()
        images.clear()
        ingress.invalidate()
        bot?.close()
        engine.close()
    }
}