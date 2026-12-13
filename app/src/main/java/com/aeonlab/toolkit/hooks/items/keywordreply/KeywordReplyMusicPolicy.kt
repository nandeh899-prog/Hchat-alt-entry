package com.aeonlab.toolkit.hooks.items.keywordreply

import java.util.Properties

/** 旧点歌命令的策略层；传输与真实发送由 MusicService 提供。 */
internal object KeywordReplyMusicPolicy {
    val sources = listOf("netease", "qq", "kugou", "kuwo", "soda", "migu")
    private val prefixes = listOf("网易点歌", "QQ点歌", "酷狗点歌", "酷我点歌", "汽水点歌", "咪咕点歌")
    // 自然语言由正常对话模型判断；这里只解析模型给出的动作，不筛选用户用词。
    val actionPrompt = "你可以调用本地点歌：结合当前消息和聊天上下文决定是否发歌。求歌、推荐、随便来一首或换一首时，选择具体真实歌名和原歌手，避免重复前面推荐；指代如‘语音版的’要沿用前文歌曲。普通聊天、陈述正在听歌、否定请求不发歌。需要发歌时在回复中加入 [MUSIC:歌名 歌手]；用户要求语音或演唱则用 [MUSIC_VOICE:歌名 歌手]；明确要求女生翻唱时用 [MUSIC_GIRL:歌名 歌手]。不要求用户带点歌指令。标签内只能放具体检索词，不能放推荐类别、Search music 或链接。不要声称已经发送，执行结果由本地确认。无需发歌就自然回复，不输出标签。"
    private val actionTag = Regex("\\[(MUSIC|MUSIC_VOICE|MUSIC_GIRL):([^\\]\\r\\n]{1,260})]", RegexOption.IGNORE_CASE)
    private val anyActionTag = Regex("\\[MUSIC(?:_VOICE|_GIRL)?:[^]\\r\\n]*]", RegexOption.IGNORE_CASE)
    fun actionCommand(answer: String, girlEnabled: Boolean, requestedVoice: Boolean = false): String? {
        val tag = actionTag.find(answer.substringAfterLast("</think>")) ?: return null
        val keyword = tag.groupValues[2].trim().trim('《', '》', '“', '”', '"')
        if (keyword.isBlank() || keyword.length > 160 || keyword.any { it in "|&[]" } ||
            keyword.startsWith("http", true) || com.aeonlab.toolkit.hooks.items.musicorder.MusicKeyword.isPlaceholder(keyword)) return null
        val girl = tag.groupValues[1].equals("MUSIC_GIRL", true) && girlEnabled
        val voice = requestedVoice || girl || !tag.groupValues[1].equals("MUSIC", true)
        return (if (voice) "语音点歌 " else "点歌 ") + (if (girl) "女生翻唱 " else "") + keyword
    }
    fun withoutActions(answer: String): String = anyActionTag.replace(answer, "").trim()
    // 旧 JSON 动作只保留读取兼容；新请求不再依赖 requested=true 或专用分类调用。
    fun intentCommand(answer: String, girlEnabled: Boolean, requestedVoice: Boolean = false): String? = runCatching {
        actionCommand(answer, girlEnabled, requestedVoice)?.let { return it }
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
    fun voiceReference(question: String, context: String): String? {
        val plain = KeywordReplyPolicy.stripAtPrefix(question, emptyList()).trim().trim('。', '！', '!', '？', '?')
        if (!Regex("^(?:我)?(?:想|要|想要)?(?:听|听听|来个|来一个|发个|发一个|发|用)?(?:刚才那首|那首|这首)?(?:的)?语音(?:版)?(?:的|吧|好吗|可以吗)?$").matches(plain)) return null
        val command = Regex("\\[已发送歌曲] (?:语音点歌|点歌) ([^\\r\\n]{1,220})").findAll(context).lastOrNull()?.groupValues?.get(1) ?: return null
        return actionCommand("[MUSIC_VOICE:$command]", false)
    }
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
