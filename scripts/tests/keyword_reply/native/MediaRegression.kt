package com.aeonlab.toolkit.hooks.items.keywordreply
import android.content.Context
import com.aeonlab.toolkit.hooks.api.core.WeChatApis as Api
import java.nio.file.Files
import java.net.InetSocketAddress
import java.util.Properties
import com.sun.net.httpserver.HttpServer
fun runMediaRegression(): Int {
    var checks = 0
    fun verify(ok: Boolean) { check(ok) { "media ${checks + 1}" }; checks++ }
    val root = Files.createTempDirectory("keyword-media-").toFile()
    val samples = linkedMapOf(
        "png" to byteArrayOf(0x89.toByte(),80,78,71,13,10,26,10,0,0,0,0),
        "gif" to "GIF89a000000".toByteArray(),
        "wav" to "RIFF0000WAVE".toByteArray(),
        "webp" to "RIFF0000WEBP".toByteArray(),
        "mp3" to "ID3000000000".toByteArray(),
        "m4a" to "0000ftypM4A soun".toByteArray(),
        "mp4" to "0000ftypisom soun vide".toByteArray(),
        "html" to "<html>error</html>".toByteArray(),
        "json" to "{\"error\":true}".toByteArray(),
        "short" to byteArrayOf(1,2,3))
    val expected = listOf(KeywordReplyMedia.Kind.IMAGE, KeywordReplyMedia.Kind.GIF, KeywordReplyMedia.Kind.AUDIO,
        KeywordReplyMedia.Kind.IMAGE, KeywordReplyMedia.Kind.AUDIO, KeywordReplyMedia.Kind.AUDIO,
        KeywordReplyMedia.Kind.VIDEO, KeywordReplyMedia.Kind.UNKNOWN, KeywordReplyMedia.Kind.UNKNOWN, KeywordReplyMedia.Kind.UNKNOWN)
    val server = HttpServer.create(InetSocketAddress("127.0.0.1",0),0)
    samples.forEach { (name, bytes) -> server.createContext("/$name") { e -> e.sendResponseHeaders(200,bytes.size.toLong()); e.responseBody.use { it.write(bytes) } } }
    server.start()
    try {
        samples.entries.forEachIndexed { i, (name, bytes) ->
            val file = root.resolve(name).apply { writeBytes(bytes) }
            verify(KeywordReplyMedia.detect(file) == expected[i])
            file.delete()
        }
        val sender = KeywordReplySender(Context(root), KeywordReplyPolicy.Input("self","friend","friend","hello",false,false,false,false,true,"",720,0),Properties())
        fun send(type: String, name: String) = sender.send(type,"http://127.0.0.1:${server.address.port}/$name") { true }
        verify(send("netImage","png"))
        verify(Api.contents.last().startsWith("image:"))
        verify(send("netGif","gif"))
        verify(Api.contents.last().startsWith("emoji:"))
        verify(!send("netGif","png"))
        verify(!send("netImage","html"))
        verify(!send("netAudio","json"))
        verify(send("netAudio","m4a"))
        verify(Api.contents.last().startsWith("voice:"))
        verify(send("netAudio","mp4"))
        verify(Api.contents.last().startsWith("video:"))
        verify(!send("netVideo","png"))
        verify(root.walkTopDown().none { it.isFile })
    } finally { server.stop(0); root.deleteRecursively() }
    return checks
}