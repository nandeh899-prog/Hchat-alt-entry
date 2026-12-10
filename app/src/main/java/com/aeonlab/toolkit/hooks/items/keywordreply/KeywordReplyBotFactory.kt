package com.aeonlab.toolkit.hooks.items.keywordreply

import android.content.Context
import com.aeonlab.toolkit.hooks.api.core.WeChatApis
import com.aeonlab.toolkit.hooks.items.musicorder.MusicService
import com.aeonlab.toolkit.utils.HLog
import org.json.JSONObject
import java.io.File
import java.util.Properties

/** 生产机器人装配：AI 传输、六平台音乐、语音、表情与文本发送都复用既有原生实现。 */
internal object KeywordReplyBotFactory {
    fun create(context: Context, snapshot: JSONObject, config: Properties): KeywordReplyBotDispatcher? {
        // 提问音频与回复共用引擎配置；即使关闭语音回复，小智长文本仍需要音频输入。
        val inputConfig = Properties().apply { putAll(config); setProperty("rai_tts_voice_reply", "true") }
        val inputTts = KeywordReplyTtsPolicy.plan(inputConfig)?.let { KeywordReplyTts(context, it) }
        val ai = KeywordReplyBotAi(snapshot) { talker, purpose, question, valid ->
            com.aeonlab.toolkit.hooks.items.autoreply.AutoReplyRuntime.requestKeywordXiaozhiText(
                context, talker, purpose, question, valid, questionAudio = { text, active ->
                    inputTts?.synthesize(text, active, preserveText = true)
                })
        }
        val music = KeywordReplyMusic(context, MusicService(context), config)
        val sender = { input: KeywordReplyPolicy.Input, text: String, valid: () -> Boolean ->
            KeywordReplySender(context, input, config).send("text", text, valid)
        }
        val quote = { input: KeywordReplyPolicy.Input, text: String, valid: () -> Boolean ->
            valid() && WeChatApis.message().sender()?.sendQuote(input.talker, input.messageId, text) == true
        }
        val plan = KeywordReplyTtsPolicy.plan(config)
        if (plan == null && config.getProperty("rai_tts_voice_reply", "false").equals("true", true)) {
            HLog.e("[AeonLab:KeywordReply] 语音回复引擎缺少凭据，回退文本")
        }
        val tts = plan?.let { KeywordReplyTts(context, it) }
        val voice = { input: KeywordReplyPolicy.Input, text: String, valid: () -> Boolean ->
            val file = tts?.synthesize(text, valid)
            if (file == null) false else try {
                valid() && WeChatApis.media()?.sendVoice(input.talker, file.absolutePath) == true
            } finally {
                // 发送完成后立即释放临时文件，避免缓存目录堆积。
                file.delete()
                file.parentFile?.delete()
            }
        }
        val reply = KeywordReplyBotReply(config, sender, quote, voice)
        val emoji = KeywordReplyEmoji(config, File(context.filesDir, "AeonLab/emojis"),
            { request, valid -> ai.emotion(request, valid) },
            sender,
            { input, path, valid -> valid() && WeChatApis.media()?.sendEmoji(input.talker, path) == true },
            { error -> HLog.e("[AeonLab:KeywordReply] 表情发送失败", error) })
        return KeywordReplyBotDispatcher(config, { account() }, ai::request, reply::send,
            music::send, { failure -> HLog.e("[AeonLab:KeywordReply] 机器人处理失败", failure) },
            { request, _, valid -> emoji.send(request, valid); false }, musicMatches = music::matches, resolveMusic = ai::musicCommand,
            diagnostic = { HLog.i("[AeonLab:KeywordReply] $it") })
    }

    private fun account(): String = runCatching {
        WeChatApis.contact().account()?.selfWxId().orEmpty()
    }.getOrDefault("")
}