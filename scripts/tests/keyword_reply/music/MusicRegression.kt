package com.aeonlab.toolkit.hooks.items.musicorder
import android.content.Context
import com.aeonlab.toolkit.hooks.api.core.WeChatApis as Api
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.nio.file.Files
fun main() {
 var assertions = 0
 fun verify(ok: Boolean) { check(ok); assertions++ }
 val cache = Files.createTempDirectory("music-regression").toFile()
 val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
 server.createContext("/song.mp3") { e ->
  e.responseHeaders.add("Content-Type", "audio/mpeg")
  e.sendResponseHeaders(200, 3); e.responseBody.use { it.write(byteArrayOf(1,2,3)) }
 }
 server.createContext("/redirect") { e -> e.responseHeaders.add("Location", "/result"); e.sendResponseHeaders(301, -1); e.close() }
 server.createContext("/loop") { e -> e.responseHeaders.add("Location", "/loop"); e.sendResponseHeaders(307, -1); e.close() }
 server.createContext("/result") { e -> e.sendResponseHeaders(200, 2); e.responseBody.use { it.write("ok".toByteArray()) } }
 server.createContext("/adaptive") { e ->
  val query = e.requestURI.query.orEmpty()
  val word = query.substringAfter("kw=", "").substringBefore('&')
  val (status, text) = when {
   word.isBlank() -> 400 to """{"msg":"缺少参数 kw"}"""
   "index=1" !in query -> 422 to """{"message":"missing parameters: index, format"}"""
   else -> 200 to """{"name":"$word","url":"https://audio.test/$word.mp3"}"""
  }
  val bytes = text.toByteArray()
  e.sendResponseHeaders(status, bytes.size.toLong()); e.responseBody.use { it.write(bytes) }
 }
 server.createContext("/probe") { e ->
  val kind = e.requestURI.query
  e.responseHeaders.add("Content-Type", if (kind == "html") "text/html" else "audio/mpeg")
  val bytes = (if (kind == "audio") "ID3sample" else "  <html>error").toByteArray()
  e.sendResponseHeaders(206, bytes.size.toLong()); e.responseBody.use { it.write(bytes) }
 }
 server.start()
 try {
  val origin = "http://127.0.0.1:${server.address.port}"
  verify(NativeMusicProvider.getBounded("$origin/adaptive", emptyMap()) { true }.isEmpty())
  verify(!NativeMusicProvider.audioPlayable("$origin/probe?html") { true })
  verify(!NativeMusicProvider.audioPlayable("$origin/probe?fake") { true })
  verify(NativeMusicProvider.audioPlayable("$origin/probe?audio") { true })
  val adaptive = MusicApiDiscovery.discoverVerified("$origin/adaptive?platform=keep", "", "qq",
      audioCheck = { true }, request = { NativeMusicProvider.getForDiscovery(it) { true } })
  verify(adaptive.template == "$origin/adaptive?platform=keep&kw={keyword}&index=1&format=json")
  verify(adaptive.result.title == "偏爱" && adaptive.verifiedTitle == "搀扶")
  verify(NativeMusicProvider.getBounded("$origin/redirect", emptyMap()) { true } == "ok")
  verify(NativeMusicProvider.getBounded("$origin/loop", emptyMap()) { true }.isEmpty())
  QQMusicOrderSettings.sharedConfig.setProperty("music_auto_fallback_enabled", "false")
  QQMusicOrderSettings.sharedConfig.setProperty("music_default_source", "qq")
  val service = MusicService(Context(cache), NativeMusicProvider { _, _, _ -> "{}" })
  val track = QQMusicTrack("歌", "歌手", "mid", "http://127.0.0.1:${server.address.port}/song.mp3", "", "", "https://y.qq.com/song")
  verify(!service.send("", "sender", "歌").sent)
  verify(!service.send("talker", "sender", "").sent)
  verify(!service.send("talker", "sender", "歌", valid = {false}).sent)
  verify(QQMusicClient.calls == 0)
  MusicService.Platform.entries.filter { it != MusicService.Platform.QQ }.forEach {
   verify(service.send("talker", "sender", "歌", it).error.contains("未搜到"))
  }
  verify(QQMusicClient.calls == 0)
  verify(!service.send("talker", "sender", "歌", card=false).sent)
  verify(QQMusicClient.calls == 0)
  verify(service.send("talker", "sender", "歌").error == "未搜到")
  QQMusicClient.handler = { QQMusicSearchResult.Unavailable }
  verify(service.send("talker", "sender", "歌").error.contains("版权"))
  QQMusicClient.handler = { QQMusicSearchResult.Success(track) }
  var valid = true
  QQMusicClient.handler = { valid = false; QQMusicSearchResult.Success(track) }
  verify(!service.send("talker", "sender", "歌", valid={valid}).sent)
  verify(Api.cards == 0)
  QQMusicClient.handler = { QQMusicSearchResult.Success(track) }
  verify(service.send("talker", "sender", "歌", customSinger="自定义").cardSent)
  verify(Api.cards == 1 && Api.singer == "自定义")
  Api.cardResult = false
  verify(service.send("talker", "sender", "歌").error == "音乐卡片发送失败")
  Api.cardResult = true; valid = true
  Api.duringCard = { valid = false }
  val cancelled = service.send("talker", "sender", "歌", voice=true, valid={valid})
  verify(cancelled.cardSent && !cancelled.voiceSent && Api.voices == 0)
  Api.duringCard = {}
  val voice = service.send("talker", "sender", "歌", card=false, voice=true)
  verify(voice.voiceSent && !voice.cardSent && voice.error.isEmpty())
  verify(!java.io.File(Api.voicePath).exists())
  verify(cache.walkTopDown().none { it.isFile })
  Api.voiceResult = false
  verify(service.send("talker", "sender", "歌", card=false, voice=true).error == "歌曲语音发送失败")
  verify(cache.walkTopDown().none { it.isFile })
  QQMusicClient.handler = { error("模拟网络失败") }
  verify(service.send("talker", "sender", "歌").error == "处理失败")
   QQMusicClient.handler = { QQMusicSearchResult.Success(track) }
   val custom = java.util.Properties().apply { setProperty("api_url_qq", "http://custom.invalid/search?keyword={keyword}") }
   val before = Api.cards
   verify(service.send("talker", "sender", "歌", config=custom).cardSent)
   verify(Api.cards == before + 1)
   var canceledDuringCustom = false
   val cancelCustom = MusicService(Context(cache), NativeMusicProvider { _, _, _ -> canceledDuringCustom = true; "{}" })
   val priorSearches = QQMusicClient.calls
   verify(!cancelCustom.send("talker", "sender", "歌", config=custom, valid={!canceledDuringCustom}).sent)
   verify(QQMusicClient.calls == priorSearches)
  val girlConfig = java.util.Properties().apply {
   setProperty("rai_enable_girlfc_plugin", "on")
  }
  val policy = com.aeonlab.toolkit.hooks.items.keywordreply.KeywordReplyMusicPolicy
  verify(policy.voicePlan("女声测试", girlConfig).keyword == "测试")
  // 明确要求翻唱时先走 girlfc，失败后仍保留其它语音源。
  verify(policy.voicePlan("女声测试", girlConfig).sources.first() == "girlfc")
  verify(policy.voicePlan("女声测试", girlConfig).sources.size > 1)
  girlConfig.setProperty("rai_voice_priority", "2")
  verify(policy.voicePlan("女声测试", girlConfig).sources.first() == "girlfc")
  girlConfig.setProperty("rai_voice_priority", "3")
  verify(policy.voicePlan("女声测试", girlConfig).sources.first() == "girlfc")
  verify(policy.parse("点歌 女生翻唱 晴天", girlConfig)?.voice == true)
  verify(policy.voicePlan("女生翻唱 晴天", girlConfig).keyword == "晴天")
  verify("girlfc" !in policy.voicePlan("测试", girlConfig).sources)
  girlConfig.setProperty("rai_girlfc_default", "on")
  verify(policy.voicePlan("测试", girlConfig).sources.first() == "girlfc")
  val base = "http://127.0.0.1:${server.address.port}"
  var girlHits = 0
  server.createContext("/girl") { e ->
   girlHits++; e.responseHeaders.add("Location", "/song.mp3")
   e.sendResponseHeaders(302, -1); e.close()
  }
  server.createContext("/girljson") { e ->
   val body = "{\"url\":\"$base/song.mp3\"}".toByteArray()
   e.sendResponseHeaders(200, body.size.toLong()); e.responseBody.use {it.write(body)}
  }
  server.createContext("/girltext") { e ->
   val body = "$base/song.mp3".toByteArray()
   e.sendResponseHeaders(200, body.size.toLong()); e.responseBody.use {it.write(body)}
  }
  Api.voiceResult = true
  for (path in listOf("girl", "girljson", "girltext")) {
   val girlService = MusicService(Context(cache), girlEndpoint = "$base/$path")
   verify(girlService.sendGirlVoice("chat", "测试", {true}).voiceSent)
   verify(cache.walkTopDown().none {it.isFile})
  }
  val girlService = MusicService(Context(cache), girlEndpoint = "$base/girl")
  verify(!girlService.sendGirlVoice("chat", "测试", {false}).sent && girlHits == 1)
  Api.voiceResult = false
  verify(!girlService.sendGirlVoice("chat", "测试", {true}).sent)
  val input = com.aeonlab.toolkit.hooks.items.keywordreply.KeywordReplyPolicy.Input("self", "chat", "sender", "", false, false, false, false, true, "", 0, 0)
  val request = com.aeonlab.toolkit.hooks.items.keywordreply.KeywordReplyMusicPolicy.Request("测试", "", true, listOf("qq"))
  val cardsBefore = Api.cards
  verify(!com.aeonlab.toolkit.hooks.items.keywordreply.KeywordReplyMusic(Context(cache), girlService).send(input, request) {true})
  verify(Api.cards == cardsBefore)
  verify(cache.walkTopDown().none {it.isFile})
  val savedShared = java.util.Properties().apply { putAll(QQMusicOrderSettings.sharedConfig) }
  val liveMusic = com.aeonlab.toolkit.hooks.items.keywordreply.KeywordReplyMusic(Context(cache),
      MusicService(Context(cache), NativeMusicProvider { _, _, _ ->
          """{"data":{"title":"测试","url":"$base/song.mp3"}}"""
      }))
  val customSource = "custom_0123456789abcdef0123456789abcdef"
  QQMusicOrderSettings.sharedConfig.apply {
      clear()
      setProperty("music_custom_sources", customSource)
      setProperty("music_source_priority", customSource)
      setProperty("music_auto_fallback_enabled", "false")
      setProperty("music_source_enabled_qq", "false")
      setProperty("api_url_$customSource", "https://custom.test/?q={keyword}")
      setProperty("api_name_path_$customSource", "data.title")
      setProperty("api_url_path_$customSource", "data.url")
      setProperty("api_voice_state_$customSource", "fail")
  }
  Api.voiceResult = true
  val customCards = Api.cards
  val customVoices = Api.voices
  verify(liveMusic.send(input, "语音点歌测试") { true })
  verify(Api.voices == customVoices + 1 && Api.cards == customCards)
  val largeImage = java.awt.image.BufferedImage(700, 700, java.awt.image.BufferedImage.TYPE_INT_RGB)
   val random = java.util.Random(7)
   for (x in 0 until 700) for (y in 0 until 700) largeImage.setRGB(x, y, random.nextInt())
   val imageBytes = java.io.ByteArrayOutputStream().also { javax.imageio.ImageIO.write(largeImage, "png", it) }.toByteArray()
   verify(imageBytes.size > 128 * 1024)
   server.createContext("/cover") { e -> e.sendResponseHeaders(200, imageBytes.size.toLong()); e.responseBody.use { it.write(imageBytes) } }
   server.createContext("/bad-cover") { e -> e.sendResponseHeaders(403, -1); e.close() }
   val alphaImage = java.awt.image.BufferedImage(300, 300, java.awt.image.BufferedImage.TYPE_INT_ARGB)
   for (x in 0 until 300) for (y in 0 until 300) alphaImage.setRGB(x, y, if (x < 150) 0x00000000 else (random.nextInt() or 0xFF000000.toInt()))
   val alphaBytes = java.io.ByteArrayOutputStream().also { javax.imageio.ImageIO.write(alphaImage, "png", it) }.toByteArray()
   server.createContext("/alpha-cover") { e -> e.sendResponseHeaders(200, alphaBytes.size.toLong()); e.responseBody.use { it.write(alphaBytes) } }
   var coverPath = "cover"
   val customService = MusicService(Context(cache), NativeMusicProvider { _, _, _ ->
       """{"data":{"title":"测试","url":"$base/song.mp3","cover":"$base/$coverPath"}}"""
   })
   Api.thumb = null
   verify(customService.send("talker", "sender", "测试", allowFallback = false).cardSent)
   verify(Api.lastXml.contains("$base/cover") && Api.thumb?.size in 1..32768)
   QQMusicOrderSettings.sharedConfig.setProperty("music_classic_card", "true")
   Api.lastXml = ""; Api.thumb = null
   verify(customService.send("talker", "sender", "测试", allowFallback = false).cardSent && Api.lastXml.contains("$base/cover") && Api.thumb != null)
   QQMusicOrderSettings.sharedConfig.setProperty("music_classic_card", "false")
   Api.lastXml = ""; Api.thumb = null
   verify(customService.send("talker", "sender", "测试", allowFallback = false).cardSent && Api.lastXml.contains("$base/cover"))
   val xmlThumb = Api.thumb!!
   coverPath = "bad-cover"
   verify(customService.send("talker", "sender", "测试", allowFallback = false).cardSent && Api.thumb == null)
   coverPath = "alpha-cover"
   Api.thumb = null
   verify(customService.send("talker", "sender", "测试", allowFallback = false).cardSent && Api.thumb != null)
   verify(alphaBytes.size > 32768 && Api.thumb!!.size in 1..32768)
   val alphaThumb = javax.imageio.ImageIO.read(java.io.ByteArrayInputStream(Api.thumb!!))
   verify(alphaThumb.colorModel.hasAlpha() && (alphaThumb.getRGB(10, 10) ushr 24) == 0)
   QQMusicOrderSettings.sharedConfig.setProperty("avatar_test", "true")
   QQMusicOrderSettings.sharedConfig.setProperty("music_classic_card", "true")
   coverPath = "bad-cover"
   val avatarRequests = java.util.concurrent.atomic.AtomicInteger()
   server.createContext("/avatar") { e -> avatarRequests.incrementAndGet(); e.sendResponseHeaders(404, -1); e.close() }
   Api.avatarUrl = "$base/avatar"
   val urlOnlyBefore = Api.urlOnlyCalls
   repeat(2) { index ->
       Api.lastXml = ""; Api.thumb = alphaBytes
       verify(customService.send("talker", "sender", "测试", allowFallback = false).cardSent)
       verify(Api.thumb == null && Api.urlOnlyCalls == urlOnlyBefore + index + 1)
       verify(listOf("thumburl", "songalbumurl", "mvCoverUrl").all { Api.lastXml.contains("<$it>$base/avatar</$it>") })
       verify(Api.lastXml.contains("<type>76</type>") && Api.lastXml.contains("appid=\"app\""))
   }
   verify(avatarRequests.get() == 0)
   Api.avatarUrl = ""; coverPath = "alpha-cover"
   verify(customService.send("talker", "sender", "测试", allowFallback = false).cardSent)
   verify(Api.lastXml.contains("$base/alpha-cover") && Api.thumb?.size in 1..32768)
   verify(Api.urlOnlyCalls == urlOnlyBefore + 2)
  QQMusicOrderSettings.sharedConfig.clear(); QQMusicOrderSettings.sharedConfig.putAll(savedShared)
   QQMusicClient.handler = { QQMusicSearchResult.Success(track.copy(coverUrl = "$base/cover")) }
   verify(service.send("talker", "sender", "歌").cardSent)
   check(Api.thumb != null && Api.thumb!!.size in 1..32768 && Api.appId == "app") { "thumb=${Api.thumb?.size} app=${Api.appId} logs=${com.aeonlab.toolkit.utils.HLog.messages.takeLast(10)}" }; assertions++
verify(xmlThumb.contentEquals(Api.thumb))
    val thumbImage = javax.imageio.ImageIO.read(java.io.ByteArrayInputStream(Api.thumb!!))
    verify(thumbImage.width <= 256 && thumbImage.height <= 256)
    QQMusicClient.handler = { QQMusicSearchResult.Success(track.copy(coverUrl = "$base/bad-cover")) }
    verify(service.send("talker", "sender", "歌").cardSent && Api.thumb == null)
    verify(com.aeonlab.toolkit.utils.HLog.messages.any { it.contains("status=403") })
   assertions += runMusicSourceRegression(Context(cache))
  assertions += runProviderRegression()
   assertions += runMusicRuntimeRegression(Context(cache), track)
  assertions += runMusicToolRegression(Context(cache))
  assertions += com.aeonlab.toolkit.hooks.items.keywordreply.runKeywordMusicRegression(Context(cache))
  println("MusicService/runtime JVM: $assertions assertions passed")
 } finally { server.stop(0); cache.deleteRecursively() }
}
