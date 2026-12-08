package com.aeonlab.toolkit.hooks.items.musicorder

/** QQ 点歌及关键词回复共用命令解析，不注册消息监听。 */
internal object QQMusicOrderCommand {
    data class Command(val keyword: String, val customSinger: String?)
    fun parse(text: String, triggers: List<String>, customSinger: Boolean): Command? {
        val clean = text.trim()
        val trigger = triggers.filter(String::isNotBlank).firstOrNull { clean.startsWith(it) } ?: return null
        var keyword = clean.removePrefix(trigger).trim()
        var singer: String? = null
        if (customSinger && keyword.contains('&')) {
            singer = keyword.substringAfter('&').trim().takeIf(String::isNotBlank)
            keyword = keyword.substringBefore('&').trim()
        }
        return keyword.takeIf(String::isNotBlank)?.let { Command(it, singer) }
    }
}
