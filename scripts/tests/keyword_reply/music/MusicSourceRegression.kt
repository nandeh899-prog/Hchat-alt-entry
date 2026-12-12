package com.aeonlab.toolkit.hooks.items.musicorder
import android.content.Context
import com.aeonlab.toolkit.hooks.api.core.WeChatApis as Api
import java.util.Properties

fun runMusicSourceRegression(context: Context): Int {
    var checks = 0
    fun verify(ok: Boolean, name: String) { check(ok) { name }; checks++ }
    val config = Properties().apply {
        setProperty("music_source_priority", "migu,kuwo,qq,migu,invalid")
        setProperty("music_source_enabled_qq", "false")
    }
    val policy = MusicSourcePolicy
    verify(policy.order(config) == listOf("migu", "kuwo", "qq", "netease", "kugou", "soda"), "order deduplicates and completes")
    verify(policy.candidates(config, "qq").take(2) == listOf("migu", "kuwo"), "disabled default skipped")
    verify(policy.candidates(config, "qq", false).isEmpty(), "explicit disabled source never searched")
    config.setProperty("music_auto_fallback_enabled", "false")
    verify(policy.candidates(config, "kuwo") == listOf("kuwo"), "fallback switch")
    config.setProperty("music_source_name_kuwo", "我的音源")
    verify(policy.label(config, "kuwo") == "我的音源", "custom display name")
    verify(policy.label(config, "qq") == "QQ 音乐", "default display name")
    verify(policy.uin("123456789") == "123456789", "custom UIN")
    verify(policy.uin("") == "3449496653" && policy.uin("abc") == "3449496653", "UIN fallback")
    val examples = mapOf("请帮我播放《晴天》这首歌" to "晴天", "我想听晴天" to "晴天",
        "帮我放一首晴天这首歌吧" to "晴天", "点歌 悲伤的歌" to "悲伤的歌", "播放 私奔吧" to "私奔吧",
        "来首听海" to "听海", "唱首晴天" to "晴天")
    examples.forEach { (text, expected) -> verify(MusicKeyword.extract(text) == expected, "natural keyword: $text") }
    verify(MusicKeyword.extract("明天天气怎么样").isEmpty(), "nonmusic stays empty")
    verify(MusicKeyword.extract("不要播放晴天").isEmpty(), "negative request")
    verify(MusicKeyword.toolQuery("《晴天》") == "晴天", "tool bare title")
    val voiceConfig = Properties().apply { setProperty("music_default_source", "migu") }
    fun voiceSources() = com.aeonlab.toolkit.hooks.items.keywordreply.KeywordReplyMusicPolicy.voicePlan("晴天", voiceConfig).sources
    verify(voiceSources().first() == "migu" && voiceSources().size == 6, "voice default alone enables all shared sources")
    voiceConfig.setProperty("music_source_enabled_qq", "false")
    verify("qq" !in voiceSources(), "voice disabled source skipped")
    voiceConfig.setProperty("music_auto_fallback_enabled", "false")
    verify(voiceSources() == listOf("migu"), "voice fallback switch applies")
    voiceConfig.setProperty("music_source_priority", "kuwo,migu")
    voiceConfig.setProperty("music_auto_fallback_enabled", "true")
    verify(voiceSources().take(2) == listOf("migu", "kuwo"), "voice preferred before fallback priority")
    voiceConfig.setProperty("music_source_enabled_migu", "false")
    verify(voiceSources().first() == "kuwo", "voice disabled default skipped")
    val saved = Properties().apply { putAll(QQMusicOrderSettings.sharedConfig) }
    val qqHandler = QQMusicClient.handler
    try {
        QQMusicOrderSettings.sharedConfig.clear()
        val shared = QQMusicOrderSettings.sharedConfig
        shared.setProperty("music_auto_fallback_enabled", "true")
        shared.setProperty("music_source_priority", "migu,kuwo,qq,netease,kugou,soda")
        policy.sources.forEach { source ->
            shared.setProperty("music_source_enabled_$source", (source in listOf("migu", "kuwo", "qq")).toString())
            shared.setProperty("api_url_$source", "https://test.invalid/$source?q={keyword}")
            shared.setProperty("api_type_$source", "自定义JSON")
            shared.setProperty("api_list_path_$source", "data")
            shared.setProperty("api_name_path_$source", "data.0.title")
            shared.setProperty("api_url_path_$source", "data.0.url")
        }
        val hits = mutableListOf<String>()
        var mode = "missing"
        var current = true
        val service = MusicService(context, NativeMusicProvider { url, _, _ ->
            if (url.startsWith("https://test.invalid/")) {
                val source = url.substringAfter("invalid/").substringBefore('?')
                hits += source
                if (mode == "cancel") current = false
                if (source == "migu" && mode == "broken") error("source unavailable")
                if (source == "kuwo") """{"data":[{"title":"晴天","url":"https://audio.test/song.mp3"}]}""" else """{"data":[]}"""
            } else "{}"
        })
        QQMusicClient.handler = { QQMusicSearchResult.NotFound }
        Api.cardResult = true; Api.duringCard = {}
        var cards = Api.cards
        verify(service.send("chat", "self", "晴天", MusicService.Platform.MIGU).sent, "not found falls back")
        verify(hits == listOf("migu", "kuwo") && Api.cards == cards + 1, "priority and stop on success")
        shared.setProperty("nickname_test", "true")
        shared.setProperty("music_nickname_suffix", " · 点播")
        Api.nickname = "好友昵称"; Api.roomNickname = "群昵称"
        service.send("room@chatroom", "sender", "晴天", MusicService.Platform.KUWO)
        verify(Api.singer == "群昵称 · 点播", "room nickname suffix in real metadata")
        service.send("friend", "sender", "晴天", MusicService.Platform.KUWO)
        verify(Api.singer == "好友昵称 · 点播", "friend nickname suffix")
        service.send("friend", "sender", "晴天", MusicService.Platform.KUWO, customSinger = "指定歌手")
        verify(Api.singer == "指定歌手", "custom singer takes precedence over nickname suffix")
        shared.remove("nickname_test"); Api.nickname = ""; Api.roomNickname = ""
        hits.clear(); mode = "broken"; cards = Api.cards
        verify(service.send("chat", "self", "晴天", MusicService.Platform.MIGU).sent, "broken API falls back")
        verify(hits == listOf("migu", "kuwo") && Api.cards == cards + 1, "failed source no duplicate send")
        hits.clear(); shared.setProperty("music_source_enabled_migu", "false")
        verify(service.send("chat", "self", "晴天", MusicService.Platform.MIGU).sent && hits == listOf("kuwo"), "disabled platform has no network request")
        shared.setProperty("music_source_enabled_migu", "true")
        hits.clear(); mode = "cancel"; cards = Api.cards
        verify(!service.send("chat", "self", "晴天", MusicService.Platform.MIGU, valid = {current}).sent && hits == listOf("migu") && Api.cards == cards, "cancel stops fallback")
        current = true; mode = "missing"; hits.clear()
        policy.sources.forEach { shared.setProperty("music_source_enabled_$it", "false") }
        verify(service.send("chat", "self", "晴天").error.contains("已启用") && hits.isEmpty(), "all disabled")
    } finally {
        QQMusicOrderSettings.sharedConfig.clear(); QQMusicOrderSettings.sharedConfig.putAll(saved)
        QQMusicClient.handler = qqHandler
    }
    return checks
}
