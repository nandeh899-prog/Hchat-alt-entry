package com.aeonlab.toolkit.hooks.items.keywordreply

import com.aeonlab.toolkit.utils.HLog
import java.io.File
import java.security.MessageDigest
import java.util.Locale

/** 微软 Edge 朗读接口：握手后发送 SSML 文本帧，按二进制帧拼接音频。 */
internal object KeywordReplyEdgeTts {
    private const val TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"
    private const val WIN_EPOCH = 11644473600L
    private const val CHROMIUM = "143.0.3650.75"
    private const val HOST = "speech.platform.bing.com"
    private const val PATH = "/consumer/speech/synthesize/readaloud/edge/v1?TrustedClientToken="

    fun synthesize(text: String, voice: String, target: File, valid: () -> Boolean): File? {
        val socket = java.net.Socket()
        try {
            socket.connect(java.net.InetSocketAddress(HOST, 443), 15_000)
            socket.soTimeout = 30_000
            val ssl = ((javax.net.ssl.SSLSocketFactory.getDefault() as javax.net.ssl.SSLSocketFactory)
                .createSocket(socket, HOST, 443, true) as javax.net.ssl.SSLSocket)
            ssl.startHandshake()
            val output = ssl.getOutputStream()
            val input = ssl.getInputStream()
            val key = java.util.Base64.getEncoder().encodeToString(ByteArray(16).also { java.security.SecureRandom().nextBytes(it) })
            val request = buildString {
                append("GET ").append(PATH).append(TOKEN).append(" HTTP/1.1\r\n")
                append("Host: ").append(HOST).append("\r\n")
                append("Upgrade: websocket\r\nConnection: Upgrade\r\n")
                append("Sec-WebSocket-Key: ").append(key).append("\r\n")
                append("Sec-WebSocket-Version: 13\r\n")
                append("Sec-MS-GEC: ").append(gec()).append("\r\n")
                append("Sec-MS-GEC-Version: 1-").append(CHROMIUM).append("\r\n")
                append("User-Agent: Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/")
                    .append(CHROMIUM).append(" Safari/537.36 Edg/").append(CHROMIUM).append("\r\n")
                append("Origin: chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold\r\n\r\n")
            }
            output.write(request.toByteArray(Charsets.ISO_8859_1))
            output.flush()
            if (!readHead(input)) return null
            val connection = connectionId()
            sendText(output, "Content-Type:application/json; charset=utf-8\r\nPath:speech.config\r\n\r\n" +
                "{\"context\":{\"synthesis\":{\"audio\":{\"metadataoptions\":{\"sentenceBoundaryEnabled\":\"false\"," +
                "\"wordBoundaryEnabled\":\"false\"},\"outputFormat\":\"audio-24khz-48kbitrate-mono-mp3\"}}}}")
            sendText(output, "X-RequestId:$connection\r\nContent-Type:application/ssml+xml\r\n" +
                "X-Timestamp:${dateString()}\r\nPath:ssml\r\n\r\n" + ssml(text, voice))
            val audio = java.io.ByteArrayOutputStream()
            while (true) {
                if (!valid()) return null
                val frame = readFrame(input) ?: break
                if (frame.first == 2) {
                    // 二进制帧前两字节是大端头部长度，其后才是音频数据。
                    if (frame.second.size < 2) continue
                    val header = ((frame.second[0].toInt() and 255) shl 8) or (frame.second[1].toInt() and 255)
                    if (frame.second.size > header + 2) audio.write(frame.second, header + 2, frame.second.size - header - 2)
                } else if (frame.first == 1) {
                    val textFrame = String(frame.second, Charsets.UTF_8)
                    if (textFrame.contains("Path:turn.end")) break
                } else if (frame.first == 8) break
            }
            val bytes = audio.toByteArray()
            if (bytes.isEmpty()) return null
            target.parentFile?.mkdirs()
            target.writeBytes(bytes)
            return target
        } catch (error: Exception) {
            HLog.e("[AeonLab:KeywordReply] Edge 语音合成失败", error)
            return null
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun ssml(text: String, voice: String): String {
        val escaped = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        val name = voice.ifBlank { "zh-CN-XiaoxiaoNeural" }
        return "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='zh-CN'>" +
            "<voice name='$name'><prosody rate='+0%' pitch='+0Hz'>$escaped</prosody></voice></speak>"
    }

    /** Sec-MS-GEC 由对齐到 5 分钟的 Windows 时间刻度与固定 token 拼接后取 SHA-256 大写十六进制。 */
    private fun gec(): String {
        var ticks = System.currentTimeMillis() / 1000L + WIN_EPOCH
        ticks -= ticks % 300L
        val raw = String.format(Locale.ROOT, "%.0f", ticks.toDouble() * 1e7) + TOKEN
        return MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02X".format(it.toInt() and 255) }
    }

    private fun connectionId(): String = java.util.UUID.randomUUID().toString().replace("-", "")

    private fun dateString(): String {
        val format = java.text.SimpleDateFormat("EEE MMM dd yyyy HH:mm:ss 'GMT+0000 (Coordinated Universal Time)'", Locale.US)
        format.timeZone = java.util.TimeZone.getTimeZone("GMT")
        return format.format(java.util.Date())
    }

    /** 读取 HTTP 响应头直到空行，非 101 视为握手失败。 */
    private fun readHead(input: java.io.InputStream): Boolean {
        val head = StringBuilder()
        while (true) {
            val line = readLine(input) ?: return false
            if (line.isEmpty()) break
            head.append(line).append('\n')
            if (head.length > 8192) return false
        }
        return head.startsWith("HTTP/1.1 101") || head.contains(" 101 ")
    }

    private fun readLine(input: java.io.InputStream): String? {
        val buffer = java.io.ByteArrayOutputStream()
        while (true) {
            val value = input.read()
            if (value < 0) return if (buffer.size() == 0) null else buffer.toString("ISO-8859-1")
            if (value == '\n'.code) return buffer.toString("ISO-8859-1").trimEnd('\r')
            buffer.write(value)
            if (buffer.size() > 4096) return null
        }
    }

    internal fun sendText(output: java.io.OutputStream, payload: String) {
        val data = payload.toByteArray(Charsets.UTF_8)
        output.write(0x81)
        when {
            data.size < 126 -> output.write(data.size or 0x80)
            data.size < 65536 -> { output.write(126 or 0x80); output.write(data.size shr 8); output.write(data.size and 255) }
            else -> {
                output.write(127 or 0x80)
                for (shift in intArrayOf(56, 48, 40, 32, 24, 16, 8, 0)) output.write((data.size.toLong() shr shift).toInt() and 255)
            }
        }
        // 客户端帧必须掩码，服务端会校验。
        val mask = ByteArray(4).also { java.security.SecureRandom().nextBytes(it) }
        output.write(mask)
        for (index in data.indices) output.write(data[index].toInt() xor mask[index % 4].toInt())
        output.flush()
    }

    /** 返回 (opcode, payload)；连接关闭或帧不完整时返回 null。 */
    private fun readFrame(input: java.io.InputStream): Pair<Int, ByteArray>? {
        val first = input.read()
        if (first < 0) return null
        val second = input.read()
        if (second < 0) return null
        val opcode = first and 0x0f
        var length = (second and 0x7f).toLong()
        if (length == 126L) {
            val high = input.read(); val low = input.read()
            if (high < 0 || low < 0) return null
            length = ((high shl 8) or low).toLong()
        } else if (length == 127L) {
            length = 0
            repeat(8) {
                val value = input.read()
                if (value < 0) return null
                length = (length shl 8) or value.toLong()
            }
        }
        if (length < 0 || length > MAX_FRAME) return null
        val payload = ByteArray(length.toInt())
        var offset = 0
        while (offset < payload.size) {
            val count = input.read(payload, offset, payload.size - offset)
            if (count <= 0) return null
            offset += count
        }
        return opcode to payload
    }

    private const val MAX_FRAME = 8 * 1024 * 1024
}