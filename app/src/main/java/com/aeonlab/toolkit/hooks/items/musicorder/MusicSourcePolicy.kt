package com.aeonlab.toolkit.hooks.items.musicorder

import java.util.Properties

/** 所有入口共享的平台开关与回退顺序；未知项、重复项不会进入请求队列。 */
internal object MusicSourcePolicy {
    val sources = listOf("qq", "netease", "kugou", "kuwo", "soda", "migu")
    val names = listOf("QQ 音乐", "网易云", "酷狗", "酷我", "汽水音乐", "咪咕")
    fun enabled(config: Properties, source: String): Boolean = source in sources &&
        config.getProperty("music_source_enabled_$source", "true").lowercase() !in setOf("false", "off", "0")
    fun label(config: Properties, source: String): String = config.getProperty("music_source_name_$source", "").trim()
        .ifBlank { names.getOrNull(sources.indexOf(source)) ?: source }
    fun order(config: Properties): List<String> =
        (config.getProperty("music_source_priority", "").split(',').map(String::trim).filter { it in sources } + sources).distinct()
    fun candidates(config: Properties, preferred: String, fallback: Boolean = true): List<String> {
        val auto = config.getProperty("music_auto_fallback_enabled", "true").lowercase() !in setOf("false", "off", "0")
        return (listOf(preferred) + if (fallback && auto) order(config) else emptyList()).distinct().filter { enabled(config, it) }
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
    fun toolQuery(text: String): String = extract(text).ifBlank { text.trim().trim('《', '》', '「', '」', '“', '”', '"').take(160) }
}
