package com.aeonlab.toolkit.hooks.items.keywordreply

import java.util.Properties
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** 有界的机器人调度器；调用者在唯一入站去重之后调用，不自行订阅任何消息源。 */
internal class KeywordReplyBotDispatcher(
    config: Properties,
    private val account: () -> String,
    private val request: (Request, () -> Boolean) -> String,
    private val send: (Request, String, () -> Boolean) -> Boolean,
    private val music: (KeywordReplyPolicy.Input, String, () -> Boolean) -> Boolean,
    private val failure: (Throwable) -> Unit,
    private val decorate: (Request, String, () -> Boolean) -> Boolean = { _, _, _ -> false },
    private val policy: KeywordReplyBotPolicy = KeywordReplyBotPolicy(),
    private val musicMatches: (String) -> Boolean = { false },
    private val diagnostic: (String) -> Unit = {}
) : AutoCloseable {
    data class Request(val input: KeywordReplyPolicy.Input, val direct: Boolean, val question: String, val context: String)
    enum class Result { IGNORED, REMEMBERED, QUEUED, RESET, SATURATED, CLOSED }
    private data class Key(val account: String, val talker: String, val direct: Boolean)
    private data class Item(val input: KeywordReplyPolicy.Input, val question: String, val valid: () -> Boolean)
    private class Batch(val generation: Long, val items: MutableList<Item> = ArrayList(), var future: ScheduledFuture<*>? = null, var revision: Long = 0)
    private val config = Properties().apply { putAll(config) }
    private val lock = Object()
    private val pending = HashMap<Key, Batch>()
    private val versions = HashMap<Key, Long>()
    private val directPolicy = KeywordReplyBotPolicy()
    private var owner = ""
    private var generation = 0L
    private var running = 0
    private var closed = false
    private val timer = ScheduledThreadPoolExecutor(1) { task -> Thread(task, "AeonLab-KeywordMerge").apply { isDaemon = true } }
        .apply { removeOnCancelPolicy = true; setExecuteExistingDelayedTasksAfterShutdownPolicy(false) }
    private val worker = ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, ArrayBlockingQueue(19),
        { task -> Thread(task, "AeonLab-KeywordBot").apply { isDaemon = true } }, ThreadPoolExecutor.AbortPolicy())

    fun receive(input: KeywordReplyPolicy.Input, valid: () -> Boolean): Result {
        if (input.account.isBlank() || input.talker.isBlank() || input.sender.isBlank() || !valid() || account() != input.account ||
            !config.getProperty("kr_bot_enable", "false").equals("true", true)) return Result.IGNORED
        synchronized(lock) {
            if (closed) return Result.CLOSED
            if (owner != input.account) {
                invalidateLocked()
                owner = input.account
            }
            val original = policy.decide(config, input)
            val stripped = KeywordReplyPolicy.stripAtPrefix(input.content, emptyList()).removePrefix("#").trim()
            val decision = if (original.kind == KeywordReplyBotPolicy.Kind.NONE &&
                config.getProperty("rai_enable_music_plugin", "false").equals("true", true) && musicMatches(stripped))
                KeywordReplyBotPolicy.Decision(KeywordReplyBotPolicy.Kind.CHAT, stripped) else original
            val direct = decision.kind == KeywordReplyBotPolicy.Kind.DIRECT || decision.kind == KeywordReplyBotPolicy.Kind.RESET_DIRECT
            val key = Key(input.account, input.talker, direct)
            if (decision.kind == KeywordReplyBotPolicy.Kind.RESET_DIRECT) {
                if (!versions.containsKey(key) && versions.size >= 256) return Result.SATURATED
                versions[key] = (versions[key] ?: 0) + 1
                pending.remove(key)?.future?.cancel(false)
                directPolicy.clearConversation(input.account, input.talker)
                lock.notifyAll()
                return Result.RESET
            }
            val previous = pending[key]
            if (decision.kind == KeywordReplyBotPolicy.Kind.NONE && previous == null) return Result.REMEMBERED
            if (input.sender == input.account && !direct) return Result.IGNORED
            if ((!versions.containsKey(key) && versions.size >= 256) || (previous == null && pending.size >= 128)) return Result.SATURATED
            if (previous != null && (previous.items.size >= 32 || previous.items.sumOf { it.question.length } + input.content.length > 65_536))
                return Result.SATURATED
            val question = if (decision.kind == KeywordReplyBotPolicy.Kind.NONE) input.content else decision.question
            if (question.isBlank() && !input.atMe) return Result.IGNORED
            if (question.length > 16_384) return Result.SATURATED
            versions.putIfAbsent(key, 0)
            val batch = previous ?: Batch(generation).also { pending[key] = it }
            batch.future?.cancel(false)
            batch.items += Item(input, question, valid)
            val version = versions.getValue(key)
            val revision = ++batch.revision
            batch.future = timer.schedule({ dispatch(key, batch, version, revision) }, decision.mergeDelayMs, TimeUnit.MILLISECONDS)
            return Result.QUEUED
        }
    }

    private fun dispatch(key: Key, batch: Batch, version: Long, revision: Long) {
        synchronized(lock) {
            if (closed || pending[key] !== batch || batch.generation != generation || batch.revision != revision) return
            pending.remove(key)
            running++
            // 入队与计数处于同一锁内；close 不会漏掉刚提交的任务。
            val queuedAt = System.nanoTime()
            try {
                worker.execute {
                    try {
                        diagnostic("机器人队列等待 ms=${TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - queuedAt)}")
                        execute(key, batch, version)
                    }
                    catch (error: Exception) { failure(error) }
                    finally { synchronized(lock) { running--; lock.notifyAll() } }
                }
            } catch (error: RejectedExecutionException) {
                running--
                lock.notifyAll()
                failure(error)
            }
        }
    }

    private fun execute(key: Key, batch: Batch, version: Long) {
        val valid = {
            !Thread.currentThread().isInterrupted && account() == key.account &&
                synchronized(lock) { !closed && generation == batch.generation && versions[key] == version } && batch.items.all { it.valid() }
        }
        if (!valid()) return
        val input = batch.items.last().input
        val question = batch.items.joinToString(" | ") { KeywordReplyPolicy.stripAtPrefix(it.question, listOf(config.getProperty("rai_bot_custom_name", ""))) }
        if (!key.direct && config.getProperty("rai_enable_music_plugin", "false").equals("true", true)) {
            val command = KeywordReplyPolicy.stripAtPrefix(question, emptyList())
            if (musicMatches(command)) {
                diagnostic("点歌固定指令已识别")
                if (music(input, command, valid)) {
                    synchronized(lock) { if (valid()) policy.remember(config, input.copy(sender = input.account), "[已发送歌曲] $command", "我") }
                    return
                }
            }
        }
        if (!valid()) return
        val memory = if (key.direct) directPolicy else policy
        val context = memory.context(config, input)
        if (!key.direct && config.getProperty("rai_enable_music_plugin", "false").equals("true", true)) {
            val reference = KeywordReplyMusicPolicy.voiceReference(question, context)
            if (reference != null && musicMatches(reference)) {
                diagnostic("语音指代命中已发送歌曲")
                val sent = music(input, reference, valid)
                if (sent && valid()) synchronized(lock) { if (valid()) memory.remember(config, input.copy(sender = input.account), "[已发送歌曲] $reference", "我") }
                if (!sent && valid()) send(Request(input, false, question, context), "这首歌的语音暂时未能发送成功，请检查已启用的音源后重试。", valid)
                return
            }
        }
        val replyRequest = Request(input, key.direct, question, context)
        val rawAnswer = request(replyRequest, valid)
            .substringAfterLast("</think>").replace(Regex("\\[AtWx=[^]\\r\\n]*]"), "").trim()
        if (!valid()) return
        val musicEnabled = !key.direct && config.getProperty("rai_enable_music_plugin", "false").equals("true", true)
        val action = if (musicEnabled) KeywordReplyMusicPolicy.actionCommand(rawAnswer,
            config.getProperty("rai_enable_girlfc_plugin", "false").lowercase() in setOf("true", "on"),
            com.aeonlab.toolkit.hooks.items.musicorder.MusicKeyword.wantsVoice(question)) else null
        if (action != null && musicMatches(action)) {
            diagnostic("AI 对话返回点歌动作 voice=${action.startsWith("语音点歌")}")
            val sent = music(input, action, valid)
            if (!valid()) return
            if (sent) {
                synchronized(lock) { if (valid()) memory.remember(config, input.copy(sender = input.account), "[已发送歌曲] $action", "我") }
                return
            }
            send(replyRequest, "这首歌暂时未能发送成功，请检查已启用的音源后重试。", valid)
            return
        }
        val cleanAnswer = KeywordReplyMusicPolicy.withoutActions(rawAnswer)
        val answer = if (com.aeonlab.toolkit.hooks.items.musicorder.MusicKeyword.isPlaceholder(cleanAnswer))
            "这次未获得有效的歌曲结果，请稍后重试。" else cleanAnswer
        if (answer.isBlank() || !valid()) return
        // 表情等附加交付在正文前尝试，失败不影响正文；其内部已复查取消状态。
        decorate(replyRequest, answer, valid)
        if (!valid()) return
        if (send(replyRequest, answer, valid) && valid()) {
            // 快捷指令与群聊共用网络传输，记忆分别保存，只有成功发送才记入回答。
            synchronized(lock) {
                if (!valid()) return
                if (key.direct) memory.remember(config, input, question)
                memory.remember(config, input.copy(sender = input.account), answer, "我")
            }
        }
    }

    private fun invalidateLocked() {
        generation++
        pending.values.forEach { it.future?.cancel(false) }
        pending.clear()
        versions.clear()
        policy.clear()
        directPolicy.clear()
        lock.notifyAll()
    }

    /** 等待实际待合并/已提交任务完成，不能用队列瞬时为空来判断空闲。 */
    fun awaitIdle(timeoutMs: Long = 10_000): Boolean {
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs.coerceAtLeast(0))
        synchronized(lock) {
            while (pending.isNotEmpty() || running != 0) {
                val remaining = deadline - System.nanoTime()
                if (remaining <= 0) return false
                TimeUnit.NANOSECONDS.timedWait(lock, remaining)
            }
            return true
        }
    }

    override fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            invalidateLocked()
            timer.shutdownNow()
            running -= worker.shutdownNow().size
            lock.notifyAll()
        }
    }
}
