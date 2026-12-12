package com.aeonlab.toolkit.hooks.items.keywordreply

import android.content.Context
import java.util.Properties
import com.aeonlab.toolkit.hooks.items.musicorder.MusicService
import com.aeonlab.toolkit.hooks.items.musicorder.QQMusicOrderSettings
import com.aeonlab.toolkit.hooks.items.musicorder.QQMusicOrderCommand

/** 只适配既有点歌服务。关键词回复的权限及开关由唯一入站端校验。 */
internal class KeywordReplyMusic(context: Context, private val service: MusicService, config: Properties = Properties()) {
    private val settings = QQMusicOrderSettings(context)
    private val config = settings.musicConfig(config)
    private fun parse(text: String) = QQMusicOrderCommand.parse(text, settings.cardTriggers(), settings.voiceTriggers(), settings.customSingerEnabled())
    fun matches(text: String): Boolean = parse(text) != null || KeywordReplyMusicPolicy.parse(text, config) != null
    fun send(input: KeywordReplyPolicy.Input, text: String, valid: () -> Boolean): Boolean {
        com.aeonlab.toolkit.utils.HLog.i("[AeonLab:KeywordReply] 点歌派发开始 thread=${Thread.currentThread().name}")
        val legacy = KeywordReplyMusicPolicy.parse(text, config)
        if (legacy?.voice == true) return deliver(input, legacy, valid)
        val command = parse(text) ?: return KeywordReplyMusicPolicy.parse(text, config)?.let { deliver(input, it, valid) } ?: false
        if (!valid()) return false
        // 独立 QQ 点歌已认领的原始指令交由它处理，关键词入口只处理其未认领的 @/机器人指令。
        if (settings.isEnabled() && input.talker in settings.allowedTalkers() && parse(input.content) != null) {
            com.aeonlab.toolkit.utils.HLog.i("[AeonLab:KeywordReply] 点歌原始指令交由独立点歌入口")
            return true
        }
        val voiceCommand = command.delivery == QQMusicOrderCommand.Delivery.VOICE
        com.aeonlab.toolkit.utils.HLog.i("[AeonLab:KeywordReply] 点歌共享服务开始 voice=$voiceCommand")
        val result = service.send(input.talker, input.sender, command.keyword, platform = service.configuredPlatform(), config = config,
            card = !voiceCommand,
            voice = voiceCommand,
            customSinger = command.customSinger, valid = valid)
        com.aeonlab.toolkit.utils.HLog.i("[AeonLab:KeywordReply] 点歌共享服务完成 sent=${result.sent}")
        if (!result.sent && result.error.isNotBlank() && valid()) {
            com.aeonlab.toolkit.hooks.api.core.WeChatApis.message().sender()?.sendText(input.talker, result.error)
        }
        // 已识别点歌指令，成功或已报告失败均结束本次处理，不再发 AI 无关回答。
        return true
    }

    private fun deliver(input: KeywordReplyPolicy.Input, request: KeywordReplyMusicPolicy.Request, valid: () -> Boolean): Boolean {
        val sent = send(input, request, valid)
        if (!sent && valid()) {
            com.aeonlab.toolkit.utils.HLog.e("[AeonLab:KeywordReply] 点歌服务未完成发送")
            com.aeonlab.toolkit.hooks.api.core.WeChatApis.message().sender()?.sendText(input.talker, "点歌未成功，请稍后重试")
        }
        return true
    }
    // 保留既有语音、女声及显式平台配置；普通点歌优先走模块共用设置。
    fun send(input: KeywordReplyPolicy.Input, request: KeywordReplyMusicPolicy.Request, valid: () -> Boolean): Boolean {
        if (request.voice) {
            val plan = KeywordReplyMusicPolicy.voicePlan(request.keyword, config)
            if (plan.keyword.isBlank()) return false
            com.aeonlab.toolkit.utils.HLog.i("[AeonLab:KeywordReply] 点歌语音开始 sources=${plan.sources.joinToString()}")
            for (source in plan.sources.filter { it == "girlfc" || com.aeonlab.toolkit.hooks.items.musicorder.MusicSourcePolicy.enabled(config, it) }) {
                if (!valid() || Thread.currentThread().isInterrupted) return false
                val result = if (source == "girlfc") service.sendGirlVoice(input.talker, plan.keyword, valid)
                else service.send(input.talker, input.sender, plan.keyword,
                    if (source == "soda") MusicService.Platform.QISHUI else MusicService.Platform.valueOf(source.uppercase(java.util.Locale.ROOT)),
                    card = false, voice = true, customSinger = request.singer.takeIf(String::isNotBlank),
                    config = config, allowFallback = false, valid = valid)
                com.aeonlab.toolkit.utils.HLog.i("[AeonLab:KeywordReply] 点歌语音源完成 source=$source sent=${result.sent}")
                if (!result.sent && valid()) com.aeonlab.toolkit.utils.HLog.e("[AeonLab:KeywordReply] 点歌语音失败 source=$source reason=${result.error}")
                if (result.sent) return true
            }
            if (!valid() || Thread.currentThread().isInterrupted) return false
            return service.send(input.talker, input.sender, plan.keyword, service.configuredPlatform(),
                card = true, voice = false, customSinger = request.singer.takeIf(String::isNotBlank),
                config = config, valid = valid).sent
        }
        return KeywordReplyMusicPolicy.execute(request, valid) { source, command, current ->
            val platform = when (source) {
                "netease" -> MusicService.Platform.NETEASE
                "qq" -> MusicService.Platform.QQ
                "kugou" -> MusicService.Platform.KUGOU
                "kuwo" -> MusicService.Platform.KUWO
                "soda" -> MusicService.Platform.QISHUI
                "migu" -> MusicService.Platform.MIGU
                else -> return@execute false
            }
            service.send(input.talker, input.sender, command.keyword, platform,
                card = !command.voice, voice = command.voice, customSinger = command.singer.takeIf(String::isNotBlank),
                config = config, allowFallback = false, valid = current).sent
        }
    }
}
