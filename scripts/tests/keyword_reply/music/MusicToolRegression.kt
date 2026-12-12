package com.aeonlab.toolkit.hooks.items.musicorder

import android.content.Context
import com.aeonlab.toolkit.hooks.api.core.WeChatApis as Api

fun runMusicToolRegression(context: Context): Int {
    QQMusicOrderSettings.sharedConfig.setProperty("music_default_source", "kugou")
    var checks = 0
    fun verify(ok: Boolean) { check(ok) { "music tool check ${checks + 1}" }; checks++ }
    var searches = 0
    var active = true
    var account = "self"
    var duringSearch: () -> Unit = {}
    val service = MusicService(context, NativeMusicProvider { url, _, _ ->
        searches++
        duringSearch()
        when {
            "mobilecdn.kugou.com" in url -> """{"data":{"info":[{"hash":"HASH","songname":"歌","singername":"歌手"}]}}"""
            "175.27" in url -> """{"data":{"url":"https://audio.test/song.mp3"}}"""
            else -> "{}"
        }
    })
    val tool = NativeMusicTool(service, "self", { account }, { active })
    val qqBefore = QQMusicClient.calls
    Api.cardResult = true; Api.duringCard = {}
    verify(tool.send("talker", "歌").cardSent)
    verify(searches > 0 && QQMusicClient.calls == qqBefore)
    Api.cardResult = false
    verify(!tool.send("talker", "歌").sent)
    val before = searches
    active = false
    verify(!tool.send("talker", "歌").sent && searches == before)
    active = true; account = "other"
    verify(!tool.send("talker", "歌").sent && searches == before)
    account = "self"
    verify(!tool.send("talker", "歌", valid = { false }).sent && searches == before)
    verify(!NativeMusicTool(service, "", { "" }, { true }).send("talker", "歌").sent && searches == before)
    Api.cardResult = true
    val cards = Api.cards
    duringSearch = { account = "other" }
    verify(!tool.send("talker", "歌").sent && Api.cards == cards)
    verify(QQMusicClient.calls == qqBefore)
    return checks
}
