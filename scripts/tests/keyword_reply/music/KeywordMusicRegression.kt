package com.aeonlab.toolkit.hooks.items.keywordreply

import android.content.Context
import com.aeonlab.toolkit.hooks.api.core.WeChatApis as Api
import com.aeonlab.toolkit.hooks.items.musicorder.*
import java.util.Properties

fun runKeywordMusicRegression(context: Context): Int {
    var checks = 0
    fun verify(ok: Boolean, name: String) {check(ok) {name}; checks++}
    val calls = mutableListOf<String>()
    val provider = NativeMusicProvider { url, _, _ -> calls.add(url); "{}" }
    val service = MusicService(context, provider)
    QQMusicClient.handler = { QQMusicSearchResult.Success(QQMusicTrack("歌", "歌手", "mid", "https://example.com/song.mp3", "", "", "https://example.com/song")) }
    Api.cardResult = true; Api.duringCard = {}
    val props = Properties().apply {setProperty("music_auto_fallback_enabled", "false")}
    val music = KeywordReplyMusic(props, service)
    val input = KeywordReplyPolicy.Input("self", "chat", "sender", "点歌测试", false, false, false, false, true, "", 0, 0)
    val before = Api.cards
    val request = KeywordReplyMusicPolicy.Request("测试", "临时歌手", false, listOf("netease", "qq", "kugou"))
    verify(music.send(input, request) {true}, "music adapter falls back from failed native provider to QQ")
    verify(Api.cards == before + 1 && Api.singer == "临时歌手", "only one actual card sent with singer")
    verify(calls.size == 1, "success stops before next provider")
    val count = QQMusicClient.calls
    verify(!music.send(input, request) {false} && QQMusicClient.calls == count, "cancel before service")
    var current = true
    val cancelService = MusicService(context, NativeMusicProvider { _, _, _ -> current = false; "{}" })
    verify(!KeywordReplyMusic(props, cancelService).send(input, request) {current}, "provider cancel returns failure")
    verify(QQMusicClient.calls == count, "provider cancel skips QQ fallback")
    verify(!music.send(input, request.copy(platforms = listOf("unknown"))) {true}, "unknown source rejected")
    return checks
}