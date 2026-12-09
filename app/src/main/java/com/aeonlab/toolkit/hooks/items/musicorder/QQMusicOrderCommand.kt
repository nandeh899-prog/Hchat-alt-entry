package com.aeonlab.toolkit.hooks.items.musicorder

/** QQ 点歌及关键词回复共用命令解析，不注册消息监听。 */
internal object QQMusicOrderCommand {
    enum class Delivery { CARD, VOICE }
    data class Command(val keyword: String, val customSinger: String?, val delivery: Delivery = Delivery.CARD)
    fun parse(text: String, triggers: List<String>, customSinger: Boolean): Command? = parse(text, triggers, emptyList(), customSinger)
    fun parse(text: String, cardTriggers: List<String>, voiceTriggers: List<String>, customSinger: Boolean): Command? {
        val clean = text.trim()
        val matchedVoice = voiceTriggers.filter(String::isNotBlank).sortedByDescending(String::length).firstOrNull { clean.startsWith(it) }
        val trigger = matchedVoice ?: cardTriggers.filter(String::isNotBlank).sortedByDescending(String::length).firstOrNull { clean.startsWith(it) } ?: return null
        var keyword = clean.removePrefix(trigger).trim()
        var singer: String? = null
        if (customSinger && keyword.contains('&')) {
            singer = keyword.substringAfter('&').trim().takeIf(String::isNotBlank)
            keyword = keyword.substringBefore('&').trim()
        }
        return keyword.takeIf(String::isNotBlank)?.let { Command(it, singer, if (matchedVoice != null) Delivery.VOICE else Delivery.CARD) }
    }
}
