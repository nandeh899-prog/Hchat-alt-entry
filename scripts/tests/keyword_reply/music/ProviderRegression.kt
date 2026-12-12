package com.aeonlab.toolkit.hooks.items.musicorder

import org.json.JSONObject
import java.util.Properties

fun runProviderRegression(): Int {
    var checks = 0
    fun verify(ok: Boolean, name: String) { check(ok) { name }; checks++ }
    val calls = mutableListOf<String>()
    val provider = NativeMusicProvider { url, _, _ ->
        calls += url
        when {
            "cloudsearch" in url -> """{"result":{"songs":[{"id":7,"name":"网易歌","ar":[{"name":"歌手甲"}],"al":{"picUrl":"https://cover.test/n.jpg"}}]}}"""
            "song/media" in url -> """{"lyric":"网易歌词"}"""
            "searchMusicBykeyWord" in url -> """{"abslist":[{"MUSICRID":"MUSIC_8","SONGNAME":"酷我歌","ARTIST":"歌手乙","albumpic":"https://cover.test/k.jpg"}]}"""
            "music.nxinxz.com" in url -> "{\"data\":{\"url\":\"\"}}"
            "haitangw.net" in url -> """{"data":{"url":"https://audio.test/kw.mp3","lyric":"酷我歌词"}}"""
            "mobilecdn.kugou.com" in url -> """{"data":{"info":[{"hash":"HASH9","songname":"酷狗歌","singername":"歌手丙","trans_param":{"union_cover":"https://cover.test/{size}.jpg"}}]}}"""
            "175.27" in url -> "bad-json"
            "music-api2" in url -> """{"data":{"url":"https://audio.test/kg.mp3","lyric":"酷狗歌词"}}"""
            "search_all" in url -> """{"songResultData":{"result":[{"contentId":"10","copyrightId":"c10","songName":"咪咕歌","singerList":[{"name":"歌手丁"}],"img1":"cover.jpg"}]}}"""
            "listen-url" in url -> """{"data":{"url":"https://audio.test/migu.mp3"}}"""
            "search/track" in url -> """{"result_groups":[{"data":[{"entity":{"track":{"id":"11","name":"汽水歌","artists":[{"name":"歌手戊"}],"album":{"url_cover":{"urls":["https://cover.test/soda.jpg"]}}}}}]}]}"""
            "share/track" in url -> """<script>_ROUTER_DATA = {"loaderData":{"track_page":{"audioWithLyricsOption":{"url":"https://audio.test/soda.mp3","lyrics":{"sentences":[{"startMs":1234,"words":[{"text":"汽水歌词"}]}]}}}}};</script>"""
            "custom.test" in url -> """[{"data":{"title":"自定义歌","artist":"自定义歌手","links":[{"url":"https://audio.test/custom.mp3"}],"id":"12"}}]"""
            else -> error("unexpected request: $url")
        }
    }
    val netease = provider.search("netease", "歌 & 名")!!
    verify(netease.title == "网易歌" && netease.lyric == "网易歌词" && netease.playUrl.contains("id=7"), "netease result and lyric")
    verify(calls.first().contains("%26") && !calls.first().contains("歌"), "keyword query encoded")
    val kw = provider.search("kuwo", "歌")!!
    verify(kw.title == "酷我歌" && kw.singer == "歌手乙" && kw.playUrl == "https://audio.test/kw.mp3", "kuwo resolver fallback")
    val kg = provider.search("kugou", "歌")!!
    verify(kg.title == "酷狗歌" && kg.coverUrl == "https://cover.test/400.jpg" && kg.lyric == "酷狗歌词", "kugou fallback and cover")
    val mg = provider.search("migu", "歌")!!
    verify(mg.title == "咪咕歌" && mg.coverUrl == "https://d.musicapp.migu.cn/cover.jpg" && mg.singer == "歌手丁", "migu metadata")
    val soda = provider.search("soda", "歌")!!
    verify(soda.title == "汽水歌" && soda.lyric == "[00:01.234]汽水歌词" && soda.playUrl == "https://audio.test/soda.mp3", "soda page parsing and timestamps")
    val config = Properties().apply {
        setProperty("api_url_qq", "https://custom.test/search?q={keyword}")
        setProperty("api_name_path_qq", "[0].data.title")
        setProperty("api_singer_path_qq", "0.data.artist")
        setProperty("api_url_path_qq", "0.data.links[0].url")
    }
    val custom = provider.search("qq", "歌&名", config)!!
    verify(custom.title == "自定义歌" && custom.singer == "自定义歌手" && custom.playUrl == "https://audio.test/custom.mp3", "custom root array nested mapping")
    verify(calls.last().contains("%26"), "custom template encoding")
    config.remove("api_url_path_qq")
    config.setProperty("api_type_qq", "二段式聚合详情型")
    config.setProperty("api_id_path_qq", "0.data.id")
    config.setProperty("api_resolver_source_qq", "netease")
    verify(provider.search("qq", "歌", config)!!.playUrl.endsWith("id=12"), "custom two step resolver")
    val discoveredTemplate = MusicApiDiscovery.template("https://music.test/search?name=%E6%99%B4%E5%A4%A9&type=json", "晴天")
    verify(discoveredTemplate == "https://music.test/search?name={keyword}&type=json", "discover single keyword parameter")
    verify(runCatching { MusicApiDiscovery.template("https://music.test/?a=晴天&b=晴天", "晴天") }.isFailure, "reject ambiguous keyword parameters")
    val discovered = MusicApiDiscovery.inspect("""{"data":{"list":[{"songname":"晴天","singer":"歌手甲","id":"D88","pic":"https://img.test/a.jpg"}]}}""", "晴天")
    verify(discovered.usable && discovered.title == "晴天" && discovered.identifier == "D88" && discovered.audio.isBlank(), "discover same-record metadata and id")
    val detail = MusicApiDiscovery.inspectDetail("""{"data":{"play":{"url":"https://audio.test/discovered.mp3"},"lyric":"LRC"}}""")
    verify(detail.usable && detail.urlPath == "data.play.url" && detail.lyricPath == "data.lyric", "discover second-stage audio and lyric paths")
    verify(!MusicApiDiscovery.inspectDetail("""{"homepage":"https://site.test/","cover":"https://img.test/a.jpg"}""").usable, "detail rejects unrelated website and image")
    verify(!MusicApiDiscovery.inspect("""{"title":"另一首歌","url":"https://audio.test/a.mp3"}""", "晴天").usable, "discovery never substitutes requested title")
    verify(!MusicApiDiscovery.inspect("""{"a":{"title":"晴天"},"b":{"url":"https://audio.test/a.mp3"}}""", "晴天").usable, "discovery does not combine unrelated records")
    verify(!MusicApiDiscovery.inspect("<html>error</html>", "晴天").usable, "discovery rejects error page")
    verify(!MusicApiDiscovery.inspectDetail("""{"data.play":{"url":"https://audio.test/a.mp3"}}""").usable, "detail rejects unrepresentable dotted key")
    val detailConfig = Properties().apply {
        setProperty("api_url_qq", "https://custom.test/search?q={keyword}")
        setProperty("api_name_path_qq", "data.list[0].songname")
        setProperty("api_id_path_qq", "data.list[0].id")
        setProperty("api_type_qq", "二段式聚合详情型")
        setProperty("api_detail_url_qq", "https://custom.test/detail?id={id}")
        setProperty("api_detail_url_path_qq", "data.play.url")
        setProperty("api_detail_lyric_path_qq", "data.lyric")
    }
    val stagedProvider = NativeMusicProvider { url, _, _ ->
        calls += url
        if ("/detail?" in url) """{"data":{"play":{"url":"https://audio.test/staged.mp3"},"lyric":"stage lyric"}}"""
        else """{"data":{"list":[{"songname":"晴天","id":"ID 7"}]}}"""
    }
    val staged = stagedProvider.search("qq", "晴天", detailConfig)!!
    verify(staged.playUrl == "https://audio.test/staged.mp3" && staged.lyric == "stage lyric", "configured second-stage resolver")
    verify(calls.last().contains("ID+7"), "detail id URL encoded")
    verify(NativeMusicProvider.path(JSONObject("""{"a":[{"x":null}]}"""), "a[0].x").isEmpty(), "JSON null not literal string")
    verify(NativeMusicProvider.path(JSONObject("""{"a":[{"x":1}]}"""), "a[99].x").isEmpty(), "invalid path no fallback field")
    val oiConfig = Properties().apply {
        setProperty("api_url_qq", "https://oi.test/?name={keyword}")
        setProperty("api_name_path_qq", "data.name")
        setProperty("api_url_path_qq", "data.url")
    }
    val oiProvider = NativeMusicProvider { _, _, _ ->
        """{"data":{"name":"可能","url":"https://audio.test/track.mp3","jumpurl":"https://music.163.com/#/song?id=7","picurl":"https://img.test/7.jpg","singers":[{"name":"队长"}]}}"""
    }
    val oi = oiProvider.search("qq", "可能", oiConfig)!!
    verify(oi.landingUrl == "https://music.163.com/#/song?id=7" && oi.playUrl == "https://audio.test/track.mp3", "custom detail URL distinct from audio")
    verify(oi.coverUrl == "https://img.test/7.jpg" && oi.singer == "队长", "custom sibling cover and singer metadata")
    val before = calls.size
    verify(provider.search("kugou", "歌", valid = { false }) == null && calls.size == before, "canceled before search no HTTP")
    var active = true
    var count = 0
    val delayed = NativeMusicProvider { _, _, _ -> count++; active = false; """{"result":{"songs":[{"id":7,"name":"迟到"}]}}""" }
    verify(delayed.search("netease", "歌", valid = { active }) == null && count == 1, "canceled response no followup or result")
    verify(provider.search("unknown", "歌") == null && calls.size == before, "unknown platform never silently uses QQ")
    return checks
}