package com.aeonlab.toolkit.hooks.items.keywordreply

import java.util.Properties

/** 旧点歌命令的策略层；传输与真实发送由 MusicService 提供。 */
internal object KeywordReplyMusicPolicy {
    val sources = listOf("netease", "qq", "kugou", "kuwo", "soda", "migu")
    private val prefixes = listOf("网易点歌", "QQ点歌", "酷狗点歌", "酷我点歌", "汽水点歌", "咪咕点歌")
    private val musicRequest = Regex("(?is)(?:发|来|放|唱|听|点|播放|想(?:听|要)|给.{0,12}放|给.{0,12}来).{0,80}(?:歌|音乐|单曲|曲子|翻唱|女声|女生|《)|(?:想听|唱一首|唱首|播放|听一下|听听|(?:来|放|唱|听)一首).{1,80}|(?:歌曲|音乐).{0,30}(?:卡片|语音|听|来一首)")
    fun naturalCandidate(text: String): Boolean = text.length <= 16_384 && (localCommand(text) != null || musicRequest.containsMatchIn(text))
    fun intentCommand(answer: String, girlEnabled: Boolean, requestedVoice: Boolean = false): String? = runCatching {
        val clean = answer.substringAfterLast("</think>").trim()
        val body = clean.substringAfter('{', "").substringBeforeLast('}', "").let { "{$it}" }
        val action = org.json.JSONObject(body)
        if (!action.optBoolean("requested", false)) return null
        val keyword = action.optString("keyword").trim().trim('《', '》', '“', '”', '"')
        if (com.aeonlab.toolkit.hooks.items.musicorder.MusicKeyword.isPlaceholder(keyword) || keyword.isBlank() || keyword.length > 160 || keyword.any { it == '\n' || it == '\r' || it == '|' || it == '&' }) return null
        val girl = action.optBoolean("girl", false) && girlEnabled
        val singer = action.optString("singer", "").trim()
        if (singer.length > 100 || singer.any { it == '\n' || it == '\r' || it == '&' || it == '|' }) return null
        (if (girl || requestedVoice || action.optBoolean("voice", false)) "语音点歌 " else "点歌 ") +
            (if (girl) "女生翻唱 " else "") + keyword + if (singer.isBlank()) "" else "&" + singer
    }.getOrNull()
    fun localCommand(text: String): String? {
        val question = KeywordReplyPolicy.stripAtPrefix(text, emptyList())
        val keyword = com.aeonlab.toolkit.hooks.items.musicorder.MusicKeyword.explicit(question)
        if (keyword.isBlank() || Regex("(?:女声|女生|翻唱|女版)").containsMatchIn(question)) return null
        val voice = Regex("(?:语音|唱一首|唱首|唱出来)").containsMatchIn(question)
        return (if (voice) "语音点歌 " else "点歌 ") + keyword
    }
    data class Request(val keyword: String, val singer: String, val voice: Boolean, val platforms: List<String>)

    fun parse(text: String, config: Properties): Request? {
        fun bool(key: String, default: Boolean = true) = config.getProperty(key)?.lowercase()?.let { it in setOf("true", "on") } ?: default
        fun configured(key: String, default: String): String? {
            for (prefix in config.getProperty(key, default).split(',', '，', '\n').map(String::trim).filter(String::isNotEmpty)) {
                if (text.startsWith(prefix)) text.substring(prefix.length).trim().takeIf(String::isNotEmpty)?.let { return it }
            }
            return null
        }
        val voicePayload = configured("voice_music_commands", "语音点歌") ?: text.takeIf { it.startsWith("语音点歌 ") }?.substringAfter("语音点歌 ")?.trim()?.takeIf(String::isNotEmpty)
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
        val legacyCandidates = if (explicit != null) {
            listOf(explicit) + if (fallback) sources.filter { it != explicit } else emptyList()
        } else {
            val enabled = sources.filter { bool(it + "_switch") && bool("multi_${it}_enabled", it == "netease") }
            enabled + sources.filter { it !in enabled && (fallback || bool(it + "_switch")) }
        }
        val shared = com.aeonlab.toolkit.hooks.items.musicorder.MusicSourcePolicy
        val candidates = if (config.containsKey("music_source_priority") || config.containsKey("music_default_source") || config.containsKey("music_custom_sources")) {
            shared.candidates(config, explicit.orEmpty(), fallback)
        } else legacyCandidates.filter { shared.enabled(config, it) }
        val girlRequested = bool("rai_enable_girlfc_plugin", false) &&
            config.getProperty("rai_girlfc_trigger", "女声,女生,女版,翻唱").split(',', '，', '\n').any { it.isNotBlank() && keyword.contains(it.trim()) }
        return Request(keyword, singer, voicePayload != null || girlRequested, candidates.distinct())
    }

    data class VoicePlan(val keyword: String, val sources: List<String>)
    fun voicePlan(keyword: String, config: Properties): VoicePlan {
        fun enabled(key: String) = config.getProperty(key, "false").lowercase() in setOf("on", "true")
        var song = keyword
        var girl = false
        var explicitGirl = false
        if (enabled("rai_enable_girlfc_plugin")) {
            val trigger = config.getProperty("rai_girlfc_trigger", "女声,女生,女版,翻唱")
                .split(',', '，', '\n').map(String::trim).firstOrNull { it.isNotEmpty() && song.contains(it) }
            if (trigger != null) { song = song.replace(trigger, "").replace("女生翻唱", "").replace("翻唱", "").trim(); girl = true; explicitGirl = true }
            else girl = enabled("rai_girlfc_default")
        }
        val legacyOrder = when (config.getProperty("rai_voice_priority", "1")) {
            "2" -> listOf("kuwo", "qq", "girlfc")
            "3" -> listOf("girlfc", "qq", "kuwo")
            else -> listOf("qq", "kuwo", "girlfc")
        }
        val shared = com.aeonlab.toolkit.hooks.items.musicorder.MusicSourcePolicy
        val sharedConfigured = config.containsKey("music_source_priority") || config.containsKey("music_default_source") || config.containsKey("music_custom_sources")
        val order = (if (sharedConfigured) shared.candidates(config,
            "") + "girlfc" else legacyOrder)
            .filter { it == "girlfc" || shared.enabled(config, it) }
        val selected = if (explicitGirl || girl && enabled("rai_girlfc_default"))
            listOf("girlfc") + order.filter { it != "girlfc" } else order.filter { it != "girlfc" || girl }
        val fallback = config.getProperty("music_auto_fallback_enabled", "true").lowercase() !in setOf("false", "off", "0")
        return VoicePlan(song, if (fallback) selected else selected.take(1))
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
