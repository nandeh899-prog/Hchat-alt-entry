package com.aeonlab.toolkit.hooks.items.musicorder

import android.content.Context
import com.aeonlab.toolkit.hooks.api.core.WeChatApis
import com.aeonlab.toolkit.hooks.api.message.WeChatMessageChangeApi
import com.aeonlab.toolkit.hooks.items.script.ScriptSendButtonHook
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

internal class QQMusicOrderRuntime(
    context: Context,
    private val logError: (String, Throwable?) -> Unit
) {
    private val alive = AtomicBoolean(true)
    private val settings = QQMusicOrderSettings(context)
    private val musicService = MusicService(context)
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "AeonLabQQMusicOrder").apply { isDaemon = true }
    }

    fun install(track: (Any) -> Unit) {
        WeChatApis.message().changes()?.let { changes ->
            runCatching { changes.install() }
                .onFailure { logError("QQ点歌数据库监听安装失败", it) }
            changes.subscribe(::onMessageChanged)?.let(track)
        }
        track(ScriptSendButtonHook.registerHandler(QQMusicOrderFeature.ID, ::onSendButton))
    }

    fun destroy() {
        alive.set(false)
        executor.shutdownNow()
    }

    private fun onSendButton(text: String): Boolean {
        if (!settings.isEnabled()) return false
        val talker = WeChatApis.interaction().chatPage()?.currentTalker().orEmpty()
        if (talker.isBlank()) return false
        when (text.trim()) {
            ENABLE_CURRENT_CHAT_COMMAND -> {
                setCurrentChatAllowed(talker, true)
                return true
            }
            DISABLE_CURRENT_CHAT_COMMAND -> {
                setCurrentChatAllowed(talker, false)
                return true
            }
        }
        if (!settings.interceptOwnCommand()) return false
        val command = parseCommand(text) ?: return false
        submit(talker, 0L, WeChatApis.contact().account()?.selfWxId().orEmpty(), command)
        return true
    }

    private fun setCurrentChatAllowed(talker: String, allowed: Boolean) {
        val next = settings.allowedTalkers().toMutableSet().apply {
            if (allowed) add(talker) else remove(talker)
        }
        settings.saveAllowedTalkers(next)
        val content = if (allowed) {
            "该聊天点歌开关已开启，其他人可以点歌了"
        } else {
            "该聊天点歌开关已关闭，只有你能点歌了"
        }
        WeChatApis.message().local()?.insertSystemMessage(talker, content, System.currentTimeMillis())
    }

    private fun onMessageChanged(change: WeChatMessageChangeApi.MessageChange) {
        if (!change.isInsert) return
        val message = change.message ?: return
        if (!settings.isEnabled() || !message.isText()) return
        if (message.isSystem()) return
        val createTime = message.createTime
        if (createTime > 0L && System.currentTimeMillis() - normalizeTime(createTime) >= MESSAGE_MAX_AGE_MS) return
        val talker = message.talker
        if (talker.isBlank()) return
        if (!message.isOutgoing() && !settings.allowedTalkers().contains(talker)) return
        val content = normalizeContent(message.content, message.isGroupChat())
        val command = parseCommand(content) ?: return
        val sender = if (message.isOutgoing()) {
            WeChatApis.contact().account()?.selfWxId().orEmpty()
        } else {
            message.getSendTalker()
        }
        submit(talker, message.msgId, sender, command)
    }

    private fun submit(talker: String, msgId: Long, sender: String, command: MusicCommand) {
        val account = WeChatApis.contact().account()?.selfWxId().orEmpty()
        if (account.isBlank() || !alive.get() || !settings.isEnabled()) return
        // 在入队时捕获账号，不能把旧账号的排队任务交给新账号执行。
        val valid = { alive.get() && settings.isEnabled() && WeChatApis.contact().account()?.selfWxId() == account }
        runCatching {
            executor.execute {
                if (valid()) runCatching { process(talker, msgId, sender, command, valid) }
                    .onFailure {
                        logError("QQ点歌处理异常", it)
                        if (valid()) sendReply(talker, msgId, "处理失败")
                    }
            }
        }.onFailure { logError("QQ点歌任务提交失败", it) }
    }

    private fun process(talker: String, msgId: Long, sender: String, command: MusicCommand, valid: () -> Boolean) {
        if (!valid()) return
        val result = musicService.send(talker, sender, command.keyword,
            card = settings.sendAsCard(), voice = settings.sendAsVoice(), customSinger = command.customSinger,
            valid = valid)
        if (result.error.isNotBlank() && valid()) sendReply(talker, msgId, result.error)
    }

    private fun parseCommand(text: String): MusicCommand? {
        val clean = text.trim()
        val trigger = settings.triggers().firstOrNull { clean.startsWith(it) } ?: return null
        var keyword = clean.removePrefix(trigger).trim()
        var customSinger: String? = null
        if (settings.customSingerEnabled()) {
            val separator = keyword.indexOf('&')
            if (separator >= 0) {
                customSinger = keyword.substring(separator + 1).trim().takeIf { it.isNotEmpty() }
                keyword = keyword.substring(0, separator).trim()
            }
        }
        return keyword.takeIf { it.isNotEmpty() }?.let { MusicCommand(it, customSinger) }
    }

    private fun sendReply(talker: String, msgId: Long, content: String) {
        val sender = WeChatApis.message().sender() ?: return
        if (msgId > 0L && sender.sendQuote(talker, msgId, content)) return
        sender.sendText(talker, content)
    }

    private fun normalizeContent(content: String, group: Boolean): String {
        if (!group) return content.trim()
        val marker = when {
            content.contains(":\n") -> ":\n"
            content.contains(":\\n") -> ":\\n"
            else -> return content.trim()
        }
        return content.substringAfter(marker).trim()
    }

    private fun normalizeTime(value: Long): Long = if (value < 100_000_000_000L) value * 1000L else value

    private fun isGroup(talker: String): Boolean = talker.endsWith("@chatroom") || talker.endsWith("@im.chatroom")

    private data class MusicCommand(val keyword: String, val customSinger: String?)

    companion object {
        private const val ENABLE_CURRENT_CHAT_COMMAND = "开启点歌"
        private const val DISABLE_CURRENT_CHAT_COMMAND = "关闭点歌"
        private const val MESSAGE_MAX_AGE_MS = 30_000L
    }
}
