package com.aeonlab.toolkit.hooks.items.keywordreply

import android.content.Context
import java.util.Properties
import com.aeonlab.toolkit.hooks.items.musicorder.MusicService
import com.aeonlab.toolkit.hooks.items.musicorder.QQMusicOrderSettings
import com.aeonlab.toolkit.hooks.items.musicorder.QQMusicOrderCommand

/** 只适配既有点歌服务。关键词回复的权限及开关由唯一入站端校验。 */
internal class KeywordReplyMusic(context: Context, private val service: MusicService, config: Properties = Properties()) {
    private val config = Properties().apply { putAll(config) }
    private val settings = QQMusicOrderSettings(context)
    private fun parse(text: String) = QQMusicOrderCommand.parse(text, settings.triggers(), settings.customSingerEnabled())
    fun matches(text: String): Boolean = parse(text) != null || KeywordReplyMusicPolicy.parse(text, config) != null
    fun send(input: KeywordReplyPolicy.Input, text: String, valid: () -> Boolean): Boolean {
        val command = parse(text) ?: return KeywordReplyMusicPolicy.parse(text, config)?.let { send(input, it, valid) } ?: false
        if (!valid()) return false
        // 独立 QQ 点歌已认领的原始指令交由它处理，关键词入口只处理其未认领的 @/机器人指令。
        if (settings.isEnabled() && input.talker in settings.allowedTalkers() && parse(input.content) != null) return true
        val result = service.send(input.talker, input.sender, command.keyword,
            card = settings.sendAsCard(), voice = settings.sendAsVoice(),
            customSinger = command.customSinger, valid = valid)
        if (!result.sent && result.error.isNotBlank() && valid()) {
            com.aeonlab.toolkit.hooks.api.core.WeChatApis.message().sender()?.sendText(input.talker, result.error)
        }
        // 已识别点歌指令，成功或已报告失败均结束本次处理，不再发 AI 无关回答。
        return true
    }

    // 保留既有语音、女声及显式平台配置；普通点歌优先走模块共用设置。
    fun send(input: KeywordReplyPolicy.Input, request: KeywordReplyMusicPolicy.Request, valid: () -> Boolean): Boolean {
        if (request.voice) {
            val plan = KeywordReplyMusicPolicy.voicePlan(request.keyword, config)
            if (plan.keyword.isBlank()) return false
            for (source in plan.sources) {
                if (!valid() || Thread.currentThread().isInterrupted) return false
                val sent = if (source == "girlfc") service.sendGirlVoice(input.talker, plan.keyword, valid).sent
                else service.send(input.talker, input.sender, plan.keyword,
                    if (source == "kuwo") MusicService.Platform.KUWO else MusicService.Platform.QQ,
                    card = false, voice = true, customSinger = request.singer.takeIf(String::isNotBlank),
                    config = config, valid = valid).sent
                if (sent) return true
            }
            if (!valid() || Thread.currentThread().isInterrupted) return false
            return service.send(input.talker, input.sender, plan.keyword, MusicService.Platform.QQ,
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
                config = config, valid = current).sent
        }
    }
}
