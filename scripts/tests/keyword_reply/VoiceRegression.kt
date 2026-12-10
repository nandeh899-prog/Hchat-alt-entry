package com.aeonlab.toolkit.hooks.items.keywordreply
import java.io.ByteArrayOutputStream
fun main() {
    for (size in listOf(0, 1, 125, 126, 65535, 65536)) {
        val text = "x".repeat(size)
        val out = ByteArrayOutputStream()
        KeywordReplyEdgeTts.sendText(out, text)
        val bytes = out.toByteArray()
        check(bytes[0].toInt() and 255 == 0x81)
        check(bytes[1].toInt() and 128 != 0) { "Client MASK bit missing for $size" }
        val code = bytes[1].toInt() and 127
        var pos = 2
        val length = when (code) {
            126 -> { pos = 4; ((bytes[2].toInt() and 255) shl 8) or (bytes[3].toInt() and 255) }
            127 -> { pos = 10; var n = 0L; for (i in 2..9) n = (n shl 8) or (bytes[i].toLong() and 255); n.toInt() }
            else -> code
        }
        check(length == size && bytes.size == pos + 4 + size)
        val mask = bytes.copyOfRange(pos, pos + 4); pos += 4
        val decoded = ByteArray(size) { (bytes[pos + it].toInt() xor mask[it % 4].toInt()).toByte() }
        check(String(decoded, Charsets.UTF_8) == text)
    }
    val fa = KeywordReplyVoiceCatalog.parseFa("1. TVB女\r\n2. 懒羊羊\n2. 重复\n无效条目\n3. ")
    check(fa.size == 2 && fa[1].id == "2" && fa[1].name == "懒羊羊")
    val ms = KeywordReplyVoiceCatalog.parseMicrosoft("""[{"ShortName":"zh-CN-XiaoxiaoNeural","Locale":"zh-CN","Gender":"Female"},{"ShortName":"zh-CN-liaoning-XiaobeiNeural","Locale":"zh-CN-liaoning","Gender":"Female"},{}]""")
    check(ms.size == 2 && ms[0].name == "晓晓（普通话女声）" && ms[1].name.contains("东北话"))
    println("Voice catalog and WebSocket boundary regression passed")
}
