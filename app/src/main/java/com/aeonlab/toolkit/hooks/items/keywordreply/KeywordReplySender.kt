package com.aeonlab.toolkit.hooks.items.keywordreply

import android.content.Context
import com.aeonlab.toolkit.hooks.api.core.WeChatApis
import com.aeonlab.toolkit.hooks.items.scheduledtask.ScheduledNetworkContent
import com.aeonlab.toolkit.hooks.items.scheduledtask.ScheduledTaskContentItem
import com.aeonlab.toolkit.hooks.items.scheduledtask.ScheduledTaskSettings
import com.aeonlab.toolkit.utils.HLog
import java.io.File
import java.util.Properties

/** 只复用公开微信发送接口，不安装 Hook；每次副作用前复查任务有效性。 */
internal class KeywordReplySender(
    private val context: Context, private val input: KeywordReplyPolicy.Input,
    private val config: Properties
) {
    fun send(type: String, value: String, valid: () -> Boolean): Boolean {
        if (!valid()) return false
        val networkType = when (type) {
            "netText" -> ScheduledTaskSettings.TYPE_NET_TEXT
            "netImage" -> ScheduledTaskSettings.TYPE_NET_IMAGE
            "netGif" -> ScheduledTaskSettings.TYPE_NET_EMOJI
            "netVideo" -> ScheduledTaskSettings.TYPE_NET_VIDEO
            "netAudio" -> ScheduledTaskSettings.TYPE_NET_VOICE
            else -> null
        }
        if (networkType != null) {
            val directory = File(context.cacheDir, "keyword_reply/${java.util.UUID.randomUUID()}")
            try {
                val resolved = ScheduledNetworkContent.resolve(ScheduledTaskContentItem(networkType, value),
                    directory, { !valid() })
                if (!valid()) return false
                val localType = if (type == "netText") "text" else
                    KeywordReplyMedia.localType(type, File(resolved.value)) ?: run {
                        HLog.e("[AeonLab:KeywordReply] 网络媒体与回复类型不符: $type")
                        return false
                    }
                val content = if (type == "netText") KeywordReplyRuleExecutor.formatText(resolved.value, config, input) else resolved.value
                return send(localType, content, valid)
            } finally { directory.deleteRecursively() }
        }
        val sender = WeChatApis.message().sender()
        val media = WeChatApis.media()
        val talker = input.talker
        fun localFile() = File(value).let { it.isFile && it.canRead() }
        return when (type) {
            "text" -> {
                if (value.isBlank() || !valid()) false
                else if (value.startsWith("[AtWx=")) {
                    val end = value.indexOf(']')
                    if (end <= 6) false else sender?.sendAt(talker, value.substring(6, end), value.substring(end + 1).trimStart()) == true
                } else sender?.sendText(talker, value) == true
            }
            "image1" -> localFile() && valid() && media?.sendImage(talker, value) == true
            "localAudio" -> localFile() && valid() && media?.sendVoice(talker, value) == true
            "gif" -> localFile() && valid() && media?.sendEmoji(talker, value) == true
            "video" -> localFile() && valid() && media?.videos()?.send(talker, value) == true
            "file" -> localFile() && valid() && media?.sendFile(talker, value, File(value).name) == true
            "favorite" -> value.isNotBlank() && valid() && media?.sendFavorite(talker, value.trim()) == true
            "card", "groupCard" -> {
                var sent = false
                val ids = value.split(";;;").map(String::trim).filter(String::isNotEmpty)
                for ((index, id) in ids.withIndex()) {
                    if (!valid()) break
                    val ok = if (type == "card") sender?.sendShareCard(talker, id) == true
                        else WeChatApis.contact().chatrooms()?.inviteChatroomMember(id, input.sender) == true
                    sent = ok || sent
                    if (index < ids.lastIndex && valid()) {
                        try { Thread.sleep(300L) } catch (_: InterruptedException) { Thread.currentThread().interrupt(); break }
                    }
                }
                sent
            }
            else -> { HLog.e("[AeonLab:KeywordReply] 未知回复类型: $type"); false }
        }
    }
}
