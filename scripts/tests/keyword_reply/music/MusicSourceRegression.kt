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
    verify(voiceSources().take(2) == listOf("kuwo", "migu"), "voice priority replaces obsolete default")
    voiceConfig.setProperty("music_source_enabled_migu", "false")
    verify(voiceSources().first() == "kuwo", "voice disabled default skipped")
    val custom = "custom_0123456789abcdef0123456789abcdef"
    val dynamic = Properties().apply {
        setProperty("music_custom_sources", "$custom,$custom,qq,../../bad")
        setProperty("music_source_priority", "$custom,qq")
        setProperty("music_source_name_$custom", "我的平台")
        setProperty("api_url_$custom", "https://source.test?q={keyword}")
        setProperty("music_api_draft_link_$custom", "draft")
    }
    verify(policy.customSources(dynamic) == listOf(custom), "custom source IDs validated and deduplicated")
    verify(policy.preferred(dynamic) == custom, "custom priority first")
    verify(policy.label(dynamic, custom) == "我的平台", "custom platform name")
    verify(policy.candidates(dynamic).first() == custom, "custom source in shared candidates")
    dynamic.setProperty("music_auto_fallback_enabled", "false")
    verify(policy.candidates(dynamic) == listOf(custom), "custom source with fallback disabled")
    dynamic.setProperty("music_source_enabled_$custom", "false")
    verify(policy.candidates(dynamic) == listOf("qq"), "disabled first source skipped even when fallback off")
    val removed = policy.removeCustom(dynamic, custom)
    verify(custom !in policy.all(removed) && custom !in policy.order(removed), "deleted custom removed from priority")
    verify(!removed.containsKey("api_url_$custom") && !removed.containsKey("music_api_draft_link_$custom") && !removed.containsKey("music_source_name_$custom"), "deleted custom clears names and API drafts")
    verify(policy.removeCustom(dynamic, "qq") == dynamic, "builtins cannot be deleted")
    val kp = com.aeonlab.toolkit.hooks.items.keywordreply.KeywordReplyMusicPolicy
    verify(kp.localCommand("我想听晴天") == "点歌 晴天", "explicit natural request skips model")
    verify(kp.localCommand("语音唱首月亮之上") == "语音点歌 月亮之上", "voice command keeps actual title")
    verify(kp.localCommand("不要播放晴天") == null, "negative local request rejected")
    verify(kp.localCommand("来一首适合下雨天的歌曲") == null, "open recommendation stays with AI")
    verify(kp.intentCommand("语音 Search music", false) == null, "tool placeholder not an action")
    verify(kp.intentCommand("""{"requested":true,"keyword":"Search music","voice":true}""", false) == null, "JSON placeholder rejected")
    verify(kp.intentCommand("说明：```json\n{\"requested\":true,\"keyword\":\"晴天\"}\n```", false) == "点歌 晴天", "JSON action tolerates explanatory wrapper")
    verify(MusicKeyword.toolQuery("语音 Search music").isEmpty(), "tool argument placeholder rejected")
    val discovery = MusicApiDiscovery
    val sample = """{"code":"200","name":"1. 破天荒---张芸京\n2. ---合唱\n3. 偏爱---半吨兄弟","url":"https://audio.test/a.aac"}"""
    val yx = "http://www.yx520.ltd/API/kwyy/api.php?msg=偏爱&a=10&n=1"
    val first = discovery.discover(yx, "", custom, audioCheck = { true }, request = { sample })
    verify(first.template.startsWith("https://") && first.result.singer == "张芸京" && first.result.title == "偏爱", "numbered list respects n even when label is an album")
    val savedList = discovery.configuration(custom, first.template, first.result)
    val selected = NativeMusicProvider { _, _, _ -> sample }.search(custom, "偏爱", savedList)
    verify(selected?.title == "偏爱" && selected.singer == "张芸京" && selected.playUrl.endsWith(".aac"), "list replay after save")
    verify(discovery.inspect(sample, "偏爱", yx.dropLast(1) + "3").singer == "半吨兄弟", "explicit n=3")
    verify(!discovery.inspect(sample, "偏爱", yx.dropLast(1) + "4").usable, "missing row rejected")
    verify(!discovery.inspect(sample, "偏爱", "https://other.test/?n=1").usable, "unrelated result cannot borrow query title")
    val ksyyBody = """{"code":"200","names":["1.偏爱（温柔版）","2.偏爱（DJ版）","3.偏爱"],"url":"https://audio.test/ks.aac"}"""
    val ksyy = "http://www.yx520.ltd/API/ksyy/api.php?msg=偏爱"
    val ks = discovery.discover(ksyy, "", custom, audioCheck = { true }, request = { ksyyBody })
    verify(ks.template.endsWith("n=1") && ks.result.title == "偏爱（温柔版）" && ks.result.audio.endsWith("ks.aac"), "ksyy numbered names pair with root url")
    verify(discovery.inspect(ksyyBody, "偏爱", "$ksyy&n=3").title == "偏爱", "ksyy honours explicit n")
    verify(!discovery.inspect(ksyyBody, "偏爱", "$ksyy&n=9").usable, "ksyy missing index rejected")
    verify(!discovery.inspect(ksyyBody, "稻香", "$ksyy&n=1").usable, "ksyy mismatched keyword rejected")
    val ksConfig = discovery.configuration(custom, ks.template, ks.result)
    val ksTrack = NativeMusicProvider { _, _, _ -> ksyyBody }.search(custom, "偏爱", ksConfig)
    verify(ksTrack?.title == "偏爱（温柔版）" && ksTrack.playUrl.endsWith("ks.aac"), "ksyy replay after save")
    val emptyBody = """{"code":"0","msg":"ok","data":[]}"""
    val empty = runCatching { discovery.discover("http://www.yx520.ltd/API/dyyy/api.php?msg=偏爱", "", custom, audioCheck = { true }, request = { emptyBody }) }
    verify(empty.isFailure && empty.exceptionOrNull()?.message.orEmpty().contains("空歌曲列表"), "empty list reported as empty result")
    verify(!discovery.inspect(emptyBody, "偏爱", "http://www.yx520.ltd/API/dyyy/api.php?msg=偏爱").usable, "empty list never usable")
    verify(discovery.templates("http://www.kuwo.cn/search/searchMusicBykeyWord?rn=1&all={keyword}", "偏爱").first().startsWith("https://"), "kuwo legacy example upgraded")
    val variants = discovery.templates("https://example.test/?msg=偏爱", "偏爱")
    verify(variants.any { "format=json" in it } && variants.any { "tpl=json" in it }, "JSON format probes")
    verify(discovery.testKeyword("https://api.test/music?msg=%E6%99%B4%E5%A4%A9&key=keep") == "晴天", "infer decoded keyword")
    verify(discovery.testKeyword("https://api.test/music") == "偏爱", "default probe keyword")
    verify(discovery.templates("https://api.test/music?msg=晴天&key=keep", "晴天").all { it.contains("key=keep") && it.contains("msg={keyword}") }, "preserve authentication and search field")
    verify(discovery.templates("https://oiapi.net/?key=keep", "偏爱").any { it.contains("/api/Kuwo?") && it.contains("key=keep") }, "host presets preserve authentication")
    verify(runCatching { discovery.templates("https://api.test/parse?url=https%3A%2F%2Faudio.test%2Fsong", "偏爱") }.isFailure, "fixed song parser cannot masquerade as search")
    val directBody = """{"data":[{"name":"晴天","singer":"周杰伦","url":"https://audio.test/song.mp3","pic":"https://img.test/cover.png"}]}"""
    val htmlFailure = runCatching {
        discovery.discover("https://api.test/music?msg=晴天", "", custom, request = { directBody }, audioCheck = { false })
    }.exceptionOrNull()
    verify(htmlFailure?.message?.contains("音频校验") == true, "reject HTML response at audio link")
    val probes = mutableListOf<String>()
    val detected = discovery.discover("https://api.test/music?msg=晴天&key=keep", "", custom,
        audioCheck = { true }, request = { url -> probes += url; if(url.contains("n=1")) directBody else "{}" })
    verify(probes.size == 4 && probes.take(3).none { it.contains("n=1") } && probes.last().contains("n=1") && detected.result.audio.endsWith("song.mp3") && detected.template.contains("n=1"), "auto complete selector after bare search response fails")
    val kuwoBody = """{"abslist":[{"SONGNAME":"晴天","ARTIST":"周杰伦","MUSICRID":"MUSIC_123","hts_MVPIC":"https://img.test/cover.png"}]}"""
    val kugouBody = """{"data":{"info":[{"songname":"晴天","singername":"周杰伦","hash":"abcdef"}]}}"""
    for ((resolver, body, expectedId) in listOf(Triple("kuwo", kuwoBody, "123"), Triple("kugou", kugouBody, "abcdef"))) {
        val hits = mutableListOf<String>()
        fun transport(url: String): String { hits += url; return if(url.startsWith("https://search.test/")) body else """{"data":{"url":"https://audio.test/song.mp3"}}""" }
        val found = discovery.discover("https://search.test/api?keyword=晴天", "", custom, audioCheck = { true }, request = ::transport)
        val savedConfig = discovery.configuration(custom, found.template, found.result)
        verify(found.result.resolver == resolver && found.result.identifier == expectedId, "infer $resolver ID and resolver")
        verify(hits.size == 2 && hits.last().contains(expectedId), "$resolver discovery actually resolves ID")
        verify(savedConfig.getProperty("api_type_$custom") == "二段式聚合详情型" && savedConfig.getProperty("api_resolver_source_$custom") == resolver, "$resolver resolver persisted")
        verify(NativeMusicProvider { url, _, _ -> transport(url) }.search(custom, "晴天", savedConfig)?.playUrl == "https://audio.test/song.mp3", "$resolver saved config works in runtime")
    }
    val unknown = """{"data":[{"name":"晴天","id":"42"}]}"""
    val manual = discovery.discover("https://search.test/api?q=晴天", "", custom, "https://detail.test/?id={id}",
        audioCheck = { true }, request = { if(it.startsWith("https://search.test/")) unknown else """{"data":{"play_url":"https://audio.test/song.mp3"}}""" })
    verify(manual.detail?.urlPath == "data.play_url", "optional explicit detail mapping")
    verify(runCatching { discovery.discover("https://search.test/api?q=晴天", "", custom, audioCheck = { true }, request = {unknown}) }.isFailure, "unknown IDs never saved without detail resolver")
    var canceledRequests = 0
    verify(runCatching { discovery.discover("https://search.test/api", "", custom, audioCheck = { true }, request = {canceledRequests++; directBody}, valid = {false}) }.isFailure && canceledRequests == 0, "cancel before discovery has no network")
    val nested = """{"data":{"song_name":"晴 天 (Live)","artists":[{"name":"周杰伦"}],"audio":{"download":"https://audio.test/a.mp3"},"art":{"cover":"https://img.test/a.jpg"}}}"""
    val nestedResult = discovery.inspect(nested, "晴天")
    verify(nestedResult.usable && nestedResult.fields["url"] == "data.audio.download", "flatten nested audio with normalized title")
    verify(nestedResult.fields["pic"] == "data.art.cover", "flatten nested cover")
    val splitSongs = """{"data":[{"name":"晴天"},{"name":"偏爱","url":"https://audio.test/other.mp3"}]}"""
    verify(!discovery.inspect(splitSongs, "晴天").usable, "flatten never borrows another array record audio")
    val listNoise = """{"title":"晴天歌单","url":"https://page.test/list","data":{"name":"晴天","downloadUrl":"https://audio.test/a.mp3"}}}"""
    verify(discovery.inspect(listNoise,"晴天").fields["name"] == "data.name", "song list metadata excluded")
    verify(discovery.templates("https://api.test/path?token=keep", "偏爱").any { it.contains("limit=1") }, "plugin limit templates ported")
    verify(discovery.templates("https://api.test/", "偏爱").any { it.contains("/music/kw.php") }, "plugin root paths ported")
    var words = mutableListOf<String>()
    val retry = discovery.discover("https://api.test/music?msg={keyword}", "test", custom, audioCheck = { true }, request = { url ->
        val word = java.net.URLDecoder.decode(url.substringAfter("msg=").substringBefore('&'), "UTF-8"); words.add(word)
        if (word == "test") """{"name":"keyword","url":"https://a.test/x.mp3"}""" else """{"name":"偏爱","url":"https://a.test/x.mp3"}"""
    })
    verify(retry.result.title == "偏爱" && words.take(2) == listOf("test", "偏爱"), "placeholder keyword retries plugin test songs")
    val repairedRequests = mutableListOf<String>()
    val repaired = discovery.discover("https://repair.test/api?msg=晴天", "", custom, audioCheck = { true }, request = { url ->
        repairedRequests += url
        if (!url.contains("n=1")) throw MusicApiDiscovery.ParameterError("缺少必填参数 n")
        """{"data":[{"title":"晴天","url":"https://audio.test/晴天.mp3"}]}"""
    })
    verify(repaired.template.contains("msg={keyword}") && repaired.template.contains("n=1") && repairedRequests.any { "n=1" in it }, "repair missing selector from HTTP error body")
    val verified = discovery.discoverVerified("https://search.test/api?msg=晴天", "", custom, audioCheck = { true }, request = { url ->
        val word = java.net.URLDecoder.decode(url.substringAfter("msg=").substringBefore('&'), "UTF-8")
        val title = if (word == "搀扶") "搀扶" else "晴天"
        """{"data":{"title":"$title","url":"https://audio.test/$title.mp3"}}"""
    })
    verify(verified.verifiedTitle == "搀扶", "discovery requires a different live song before save")
    verify(runCatching { discovery.discoverVerified("https://search.test/api?msg=晴天", "", custom,
        audioCheck = { true }, request = { """{"data":{"title":"晴天","url":"https://audio.test/same.mp3"}}""" }) }.isFailure, "fixed-song endpoint rejected during change-song verification")
    verify(kp.voiceReference("我想听语音版的", "我: [已发送歌曲] 点歌 晴天 周杰伦") == "语音点歌 晴天 周杰伦", "voice reference uses sent song")
    verify(kp.voiceReference("不要语音", "我: [已发送歌曲] 点歌 晴天") == null, "negative reference not executed")
    verify(kp.voiceReference("语音版的", "群友: 推荐晴天") == null, "unsent song never used for local reference")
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
        shared.setProperty("music_custom_sources", custom)
        shared.setProperty("music_source_enabled_$custom", "true")
        shared.setProperty("music_source_priority", "$custom,kuwo,qq")
        shared.setProperty("api_url_$custom", "https://test.invalid/kuwo?q={keyword}")
        shared.setProperty("api_name_path_$custom", "data.0.title")
        shared.setProperty("api_url_path_$custom", "data.0.url")
        shared.remove("music_classic_card")
        hits.clear(); cards = Api.cards
        verify(service.send("chat", "self", "晴天", allowFallback = false).sent && hits == listOf("kuwo") && Api.cards == cards + 1, "custom source delivers music card without enum mapping")
        hits.clear(); cards = Api.cards
        fun parseXml(text: String) = javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(text.byteInputStream()).getElementsByTagName("appmsg").item(0) as org.w3c.dom.Element
        val card = parseXml(Api.lastXml)
        verify(card.getAttribute("appid") == "app" && card.getElementsByTagName("type").item(0).textContent == "76", "custom route keeps configured AppID")
        verify(card.getElementsByTagName("dataurl").item(0).textContent == "https://audio.test/song.mp3", "play URL in custom card")
        val cover = "https://img.test/a?x=1&y=2"
        val special = QQMusicTrack("春&秋<歌>", "歌手", "mid", "https://a.test/play?a=b&c=d", "歌词]]>", cover, "https://a.test/view")
        val escaped = parseXml(service.musicCardXml(special, "甲&乙", cover, "a\"b"))
        verify(escaped.getAttribute("appid") == "a\"b" && escaped.getElementsByTagName("title").item(0).textContent == special.title, "XML escaped")
        verify(listOf("thumburl", "songalbumurl").all { escaped.getElementsByTagName(it).item(0).textContent == cover }, "custom cover fields preserved")
        verify(escaped.getElementsByTagName("mvCoverUrl").length == 0, "square cover field removed to avoid black bars")
        verify(escaped.getElementsByTagName("mvSingerName").item(0).textContent == "甲&乙" && escaped.getElementsByTagName("songlyric").item(0).textContent == special.lyric, "artist and lyrics survive XML")
        val keywordMusic = com.aeonlab.toolkit.hooks.items.keywordreply.KeywordReplyMusic(context, service, shared)
        val customRequest = kp.parse("点歌 晴天", shared)!!
        verify(customRequest.platforms.first() == custom, "keyword parser keeps custom first")
        val input = com.aeonlab.toolkit.hooks.items.keywordreply.KeywordReplyPolicy.Input(account = "self", talker = "chat", sender = "sender", content = "点歌 晴天", group = false, atMe = false, atAll = false, foreground = false, friend = true, source = "", minuteOfDay = 0, dailyCount = 0, messageId = 1L)
        verify(keywordMusic.send(input, customRequest) { true } && hits == listOf("kuwo"), "keyword card custom platform delivered")
        verify(kp.voicePlan("晴天", shared).sources.first() == custom, "voice queue accepts custom platform")
        // Adapter constructed before a platform edit must see the new source on the next send.
        shared.setProperty("music_source_enabled_qq", "false")
        shared.setProperty("music_auto_fallback_enabled", "false")
        shared.setProperty("api_voice_state_$custom", "fail")
        Api.voiceResult = false
        hits.clear(); cards = Api.cards
        val voiceRequest = kp.parse("语音点歌 晴天", shared)!!
        verify(!keywordMusic.send(input, voiceRequest) { true } && hits == listOf("kuwo") && Api.cards == cards,
            "custom voice attempts current source and never degrades into card")
        shared.setProperty("music_auto_fallback_enabled", "true")
        shared.setProperty("music_source_enabled_qq", "true")
        val nativeTool = NativeMusicTool(service, "self", { "self" }, { true })
        hits.clear(); verify(!nativeTool.send("chat", "Search music").sent && hits.isEmpty(), "native tool placeholder never queries network")
        shared.remove("music_custom_sources")
        shared.setProperty("music_source_priority", "migu,kuwo,qq,netease,kugou,soda")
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
