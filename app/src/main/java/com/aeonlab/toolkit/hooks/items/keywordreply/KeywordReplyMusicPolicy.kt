package com.aeonlab.toolkit.hooks.items.keywordreply

import java.util.Properties

/** 旧点歌命令的策略层；传输与真实发送由 MusicService 提供。 */
internal object KeywordReplyMusicPolicy {
    val sources = listOf("netease", "qq", "kugou", "kuwo", "soda", "migu")
    private val prefixes = listOf("网易点歌", "QQ点歌", "酷狗点歌", "酷我点歌", "汽水点歌", "咪咕点歌")
    data class Request(val keyword: String, val singer: String, val voice: Boolean, val platforms: List<String>)

    fun parse(text: String, config: Properties): Request? {
        fun bool(key: String, default: Boolean = true) = config.getProperty(key)?.equals("true", true) ?: default
        fun configured(key: String, default: String): String? {
            for (prefix in config.getProperty(key, default).split(',', '，', '\n').map(String::trim).filter(String::isNotEmpty)) {
                if (text.startsWith(prefix)) text.substring(prefix.length).trim().takeIf(String::isNotEmpty)?.let { return it }
            }
            return null
        }
        val voicePayload = configured("voice_music_commands", "语音点歌")
        val cardPayload = if (voicePayload == null) configured("card_music_commands", "点歌") else null
        var explicit: String? = null
        val payload = voicePayload ?: cardPayload ?: if (text.startsWith("点歌")) text.substring(2).trim() else {
            val index = prefixes.indexOfFirst { text.startsWith(it) && bool(sources[prefixes.indexOf(it)] + "_switch") }
            if (index < 0) return null
            explicit = sources[index]
            text.substring(prefixes[index].length).trim()
        }
        val keyword = payload.substringBefore('&').trim()
        if (keyword.isEmpty()) return null
        val singer = payload.substringAfter('&', "").trim()
        val fallback = bool("music_auto_fallback_enabled")
        val candidates = if (explicit != null) {
            listOf(explicit) + if (fallback) sources.filter { it != explicit } else emptyList()
        } else {
            val enabled = sources.filter { bool(it + "_switch") && bool("multi_${it}_enabled", it == "netease") }
            enabled + sources.filter { it !in enabled && (fallback || bool(it + "_switch")) }
        }
        return Request(keyword, singer, voicePayload != null, candidates.distinct())
    }

    data class VoicePlan(val keyword: String, val sources: List<String>)
    fun voicePlan(keyword: String, config: Properties): VoicePlan {
        fun enabled(key: String) = config.getProperty(key, "false").lowercase() in setOf("on", "true")
        var song = keyword
        var girl = false
        if (enabled("rai_enable_girlfc_plugin")) {
            val trigger = config.getProperty("rai_girlfc_trigger", "女声,女生,女版,翻唱")
                .split(',', '，', '\n').map(String::trim).firstOrNull { it.isNotEmpty() && song.contains(it) }
            if (trigger != null) { song = song.replace(trigger, "").trim(); girl = true }
            else girl = enabled("rai_girlfc_default")
        }
        val order = when (config.getProperty("rai_voice_priority", "1")) {
            "2" -> listOf("kuwo", "qq", "girlfc")
            "3" -> listOf("girlfc", "qq", "kuwo")
            else -> listOf("qq", "kuwo", "girlfc")
        }
        return VoicePlan(song, order.filter { it != "girlfc" || girl })
    }

    /** 已成功发送就立即结束；失败或取消不会重复已成功的副作用。 */
    fun execute(request: Request, valid: () -> Boolean, send: (String, Request, () -> Boolean) -> Boolean): Boolean {
        for (source in request.platforms) {
            if (!valid() || Thread.currentThread().isInterrupted) return false
            if (send(source, request, valid)) return true
        }
        return false
    }
}
