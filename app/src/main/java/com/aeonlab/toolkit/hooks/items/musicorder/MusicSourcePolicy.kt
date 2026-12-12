package com.aeonlab.toolkit.hooks.items.musicorder

import java.util.Properties

/** 所有入口共享的平台开关与回退顺序；未知项、重复项不会进入请求队列。 */
internal object MusicSourcePolicy {
    val sources = listOf("qq", "netease", "kugou", "kuwo", "soda", "migu")
    val names = listOf("QQ 音乐", "网易云", "酷狗", "酷我", "汽水音乐", "咪咕")
    fun customSources(config: Properties): List<String> = config.getProperty("music_custom_sources", "")
        .split(',').map(String::trim).filter { Regex("custom_[a-f0-9]{32}").matches(it) }.distinct()
    fun all(config: Properties): List<String> = sources + customSources(config)
    fun enabled(config: Properties, source: String): Boolean = source in all(config) &&
        config.getProperty("music_source_enabled_$source", "true").lowercase() !in setOf("false", "off", "0")
    fun label(config: Properties, source: String): String = config.getProperty("music_source_name_$source", "").trim()
        .ifBlank { names.getOrNull(sources.indexOf(source)) ?: "自定义音乐源" }
    fun order(config: Properties): List<String> {
        val available = all(config)
        // 旧默认源只用于首次迁移；保存过优先级后永远由优先级决定首选。
        val saved = config.getProperty("music_source_priority")
            ?: config.getProperty("music_default_source", "")
        return (saved.split(',').map(String::trim).filter { it in available } + available).distinct()
    }
    fun preferred(config: Properties): String = order(config).firstOrNull { enabled(config, it) }.orEmpty()
    fun candidates(config: Properties, preferred: String = "", fallback: Boolean = true): List<String> {
        val auto = config.getProperty("music_auto_fallback_enabled", "true").lowercase() !in setOf("false", "off", "0")
        val first = preferred.ifBlank { preferred(config) }
        return (listOf(first) + if (fallback && auto) order(config) else emptyList()).distinct().filter { enabled(config, it) }
    }
    fun sourceKeys(config: Properties, source: String): Set<String> = config.stringPropertyNames().filter {
        (it.startsWith("api_") || it.startsWith("music_api_")) && it.endsWith("_$source") ||
            it == "music_source_name_$source" || it == "music_source_enabled_$source"
    }.toSet()
    fun removeCustom(config: Properties, source: String): Properties = Properties().apply {
        putAll(config)
        if (source !in customSources(config)) return@apply
        sourceKeys(config, source).forEach { remove(it) }
        setProperty("music_custom_sources", customSources(config).filter { it != source }.joinToString(","))
        setProperty("music_source_priority", order(config).filter { it != source }.joinToString(","))
        if (getProperty("music_default_source") == source) remove("music_default_source")
    }
    fun uin(value: String): String = value.trim().takeIf { it.length in 5..20 && it.all(Char::isDigit) } ?: "3449496653"
}

/** 只剥离明确请求的边界词，保留歌名内部的“歌”“吧”等字符。 */
internal object MusicKeyword {
    fun extract(text: String): String {
        val raw = text.trim()
        if (Regex("^(?:请)?(?:不要|别|不想|不需要).{0,12}(?:播放|听|点歌|唱|发|音乐)").containsMatchIn(raw)) return ""
        val intent = Regex("(?:点歌|播放|想听|想要听|听听|听一下|听一首|听首|听歌|放一首|放首|来一首|来首|发一首|发首|唱一首|唱首|发.{0,8}(?:歌|音乐)|音乐卡片)")
        if (!intent.containsMatchIn(raw)) return ""
        Regex("《([^》]{1,160})》").find(raw)?.groupValues?.get(1)?.let { return it.trim() }
        var value = raw.replace(Regex("^[，,。！!？?\\s]+|[，,。！!？?]+$"), "")
        value = value.replace(Regex("^(?:(?:请|麻烦|能不能|可以|帮我|给我|我|你|一下)\\s*)+"), "")
        value = value.replace(Regex("^(?:想要听|想听|播放一下|播放|点歌|听一下|听一首|听首|听听|听歌|放一首|放首|来一首|来首|发一首|发首|唱一首|唱首)\\s*"), "")
        value = value.replace(Regex("(?:这首歌曲|这首歌|这首音乐|的音乐卡片|音乐卡片)(?:给我)?(?:听听|听一下|吧|好吗|可以吗)?$"), "")
        return value.trim().trim('《', '》', '「', '」', '“', '”', '"').take(160)
    }
    fun isPlaceholder(text: String): Boolean = Regex("(?i)search[\\s_]+music").containsMatchIn(text) || text.trim().replace(Regex("[\\s_`*:.。！!]+"), "")
        .lowercase() in setOf("searchmusic", "语音searchmusic", "点歌searchmusic", "语音点歌searchmusic", "搜索音乐", "搜索歌曲")
    fun wantsVoice(text: String): Boolean = Regex("(?:语音|唱一首|唱首|唱出来)").containsMatchIn(text)
    fun toolQuery(text: String): String {
        if (isPlaceholder(text)) return ""
        return extract(text).ifBlank { text.trim().trim('《', '》', '「', '」', '“', '”', '"').take(160) }
    }
    /** 仅处理完整、明确的当前请求；推荐、指代和开放式选歌仍交给模型。 */
    fun explicit(text: String): String {
        val normalized = text.trim().replace(Regex("^(?:给我|帮我)?发(?:个|首)?语音版\\s*"), "语音点歌 ")
        val raw = normalized.replace(Regex("^(?:用语音|语音)"), "").replace(Regex("(?<=听)(?:语音版的?|语音的|语音版)\\s*"), "")
        if (raw.contains('|') || Regex("(?:不要|别|不想|不需要|推荐|随便|适合|好听|上一首|刚才|那首|这首$|什么|怎么|能否)").containsMatchIn(raw)) return ""
        val quoted = Regex("《([^》]{1,160})》").find(raw)
        if (quoted != null) return extract(raw).takeUnless(::isPlaceholder).orEmpty()
        val strict = Regex("^(?:(?:请|麻烦|能不能|可以|帮我|给我|我|你|用语音|语音|一下)\\s*)*(?:想要听|想听|播放一下|播放|点歌|听一下|听一首|听首|听听|听歌|放一首|放首|来一首|来首|发一首|发首|唱一首|唱首)\\s*(.{1,100})$")
        if (!strict.matches(raw)) return ""
        val value = extract(raw.replace(Regex("^(?:用语音|语音)"), ""))
            .replace(Regex("(?:听听|听一下|好吗|可以吗|谢谢)$"), "").trim()
        if (value.isBlank() || isPlaceholder(value) || value in setOf("歌", "歌曲", "音乐", "一首歌", "一首", "首歌")) return ""
        if (Regex("(?:给我|听听|听一下|可以吗|好吗|好不好|谢谢|唱出来)").containsMatchIn(value)) return ""
        return value
    }
}
