package com.aeonlab.toolkit.hooks.items.keywordreply
import android.content.Context
import com.aeonlab.toolkit.hooks.api.core.WeChatApis as Api
import com.aeonlab.toolkit.hooks.items.musicorder.*
fun runKeywordMusicRegression(context: Context): Int {
    var checks = 0
    fun verify(ok: Boolean, name: String) { check(ok) { name }; checks++ }
    QQMusicOrderSettings.sharedConfig.setProperty("music_default_source", "qq")
    val service = MusicService(context, NativeMusicProvider { _, _, _ -> error("QQ adapter must use QQ service") })
    QQMusicClient.handler = { QQMusicSearchResult.Success(QQMusicTrack("歌", "歌手", "mid", "https://example.com/song.mp3", "", "", "https://example.com/song")) }
    Api.cardResult = true; Api.duringCard = {}
    QQMusicOrderSettings.customSinger = true
    val music = KeywordReplyMusic(context, service)
    val input = KeywordReplyPolicy.Input("self", "chat", "sender", "点歌测试", false, false, false, false, true, "", 0, 0)
    val before = Api.cards
    verify(music.matches("点歌测试&临时歌手") && !music.matches("普通聊天"), "shared trigger parser")
    verify(music.send(input, "点歌测试&临时歌手") {true}, "existing music service handles command")
    verify(Api.cards == before + 1 && Api.singer == "临时歌手", "one card with shared singer setting")
    val count = QQMusicClient.calls
    verify(!music.send(input, "点歌测试") {false} && QQMusicClient.calls == count, "canceled before service")
    verify(!music.send(input, "普通聊天") {true}, "nonmusic untouched")
    QQMusicOrderSettings.allowed = setOf("chat")
    verify(music.send(input, "点歌测试") {true} && QQMusicClient.calls == count, "independent runtime owns raw command")
    verify(music.send(input.copy(content = "@分身 点歌测试"), "点歌测试") {true} && QQMusicClient.calls == count + 1, "at command handled by keyword adapter")
    QQMusicOrderSettings.allowed = emptySet(); QQMusicOrderSettings.customSinger = false
    return checks
}
