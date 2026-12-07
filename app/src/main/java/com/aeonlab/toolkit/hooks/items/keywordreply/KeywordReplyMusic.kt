package com.aeonlab.toolkit.hooks.items.keywordreply

import com.aeonlab.toolkit.hooks.items.musicorder.MusicService
import java.util.Properties

/** 命令策略与六平台真实音乐服务之间的唯一适配，失败才继续下一平台。 */
internal class KeywordReplyMusic(config: Properties, private val service: MusicService) {
    private val config = Properties().apply { putAll(config) }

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
