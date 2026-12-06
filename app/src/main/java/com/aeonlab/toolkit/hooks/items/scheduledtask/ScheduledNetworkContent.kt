package com.aeonlab.toolkit.hooks.items.scheduledtask

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URI

/** 网络内容先准备一次，再复用于多个发送目标。临时文件由调用者清理。 */
internal object ScheduledNetworkContent {
    fun resolve(item: ScheduledTaskContentItem, directory: File, canceled: () -> Boolean): ScheduledTaskContentItem {
        var failure: Throwable? = null
        for (address in (listOf(item.value) + item.backupUrls).distinct()) {
            repeat(3) { attempt ->
                if (canceled() || Thread.currentThread().isInterrupted) throw InterruptedException()
                var file: File? = null
                var connection: HttpURLConnection? = null
                try {
                    connection = openFollowingRedirects(address, item, canceled)
                    if (item.type == ScheduledTaskSettings.TYPE_NET_TEXT) {
                        val started = System.nanoTime()
                        val text = connection.inputStream.bufferedReader().use { reader ->
                            val result = StringBuilder()
                            val buffer = CharArray(4096)
                            while (true) {
                                if (canceled() || Thread.currentThread().isInterrupted) throw InterruptedException()
                                require((System.nanoTime() - started) / 1_000_000 < 120_000) { "文本下载超时" }
                                val count = reader.read(buffer)
                                if (count < 0) break
                                require(result.length + count <= 1_048_576) { "文本响应过大" }
                                result.append(buffer, 0, count)
                            }
                            result.toString()
                        }
                        return ScheduledTaskContentItem(ScheduledTaskSettings.TYPE_TEXT, extract(text, item.jsonPath))
                    }
                    directory.mkdirs()
                    file = File.createTempFile("scheduled_", ".media", directory)
                    val started = System.nanoTime()
                    connection.inputStream.use { input ->
                        file.outputStream().use { output ->
                            val buffer = ByteArray(32 * 1024)
                            var total = 0L
                            while (true) {
                                if (canceled() || Thread.currentThread().isInterrupted) throw InterruptedException()
                                require((System.nanoTime() - started) / 1_000_000 < 120_000) { "媒体下载超时" }
                                val count = input.read(buffer)
                                if (count < 0) break
                                total += count
                                require(total <= 100L * 1024 * 1024) { "媒体超过100MB" }
                                output.write(buffer, 0, count)
                            }
                            require(total > 0) { "媒体为空" }
                        }
                    }
                    if (item.type == ScheduledTaskSettings.TYPE_NET_EMOJI) {
                        val extension = file.inputStream().use { input ->
                            val header = ByteArray(12)
                            val size = input.read(header)
                            emojiExtension(header.copyOf(size.coerceAtLeast(0)))
                        } ?: error("网络表情不是 GIF/PNG/JPEG/WebP 图片，请使用图片直链")
                        val renamed = File(file.parentFile, file.nameWithoutExtension + extension)
                        require(file.renameTo(renamed)) { "无法准备表情文件" }
                        file = renamed
                    }
                    val type = when (item.type) {
                        ScheduledTaskSettings.TYPE_NET_IMAGE -> ScheduledTaskSettings.TYPE_IMAGE
                        ScheduledTaskSettings.TYPE_NET_VIDEO -> ScheduledTaskSettings.TYPE_VIDEO
                        ScheduledTaskSettings.TYPE_NET_VOICE -> ScheduledTaskSettings.TYPE_VOICE
                        else -> ScheduledTaskSettings.TYPE_EMOJI
                    }
                    return ScheduledTaskContentItem(type, file.absolutePath)
                } catch (e: Exception) {
                    file?.delete()
                    if (e is InterruptedException) throw e
                    failure = e
                } finally {
                    connection?.disconnect()
                }
                if (attempt < 2) Thread.sleep((attempt + 1) * 1000L)
            }
        }
        throw IllegalStateException("主源及备用源均失败", failure)
    }

    internal fun emojiExtension(header: ByteArray): String? {
        fun starts(vararg signature: Int) = header.size >= signature.size &&
            signature.indices.all { (header[it].toInt() and 255) == signature[it] }
        return when {
            header.size >= 6 && (String(header, 0, 6, Charsets.US_ASCII) in setOf("GIF87a", "GIF89a")) -> ".gif"
            starts(137, 80, 78, 71, 13, 10, 26, 10) -> ".png"
            starts(255, 216, 255) -> ".jpg"
            header.size >= 12 && String(header, 0, 4, Charsets.US_ASCII) == "RIFF" &&
                String(header, 8, 4, Charsets.US_ASCII) == "WEBP" -> ".webp"
            else -> null
        }
    }
    private fun openFollowingRedirects(
        address: String, item: ScheduledTaskContentItem, canceled: () -> Boolean
    ): HttpURLConnection {
        var uri = URI(address.trim())
        var method = if (item.type == ScheduledTaskSettings.TYPE_NET_TEXT) item.method else "GET"
        val visited = HashSet<URI>()
        repeat(6) {
            if (canceled() || Thread.currentThread().isInterrupted) throw InterruptedException("网络任务已取消")
            require(uri.scheme == "https" || uri.scheme == "http") { "仅支持 HTTP/HTTPS" }
            require(visited.add(uri)) { "网络请求发生循环跳转" }
            val connection = uri.toURL().openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 15_000
                connection.readTimeout = 30_000
                connection.instanceFollowRedirects = false
                connection.setRequestProperty("User-Agent", "Mozilla/5.0")
                if (item.type == ScheduledTaskSettings.TYPE_NET_EMOJI &&
                    uri.host?.lowercase() in setOf("img.doutupk.com", "img.doutula.com")) {
                    connection.setRequestProperty("Referer", "https://www.doutula.com/")
                }
                connection.requestMethod = method
                if (method == "POST") {
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    connection.outputStream.use { it.write(item.postBody.toByteArray(Charsets.UTF_8)) }
                }
                val status = connection.responseCode
                if (status in listOf(301, 302, 303, 307, 308)) {
                    val location = connection.getHeaderField("Location")
                    require(!location.isNullOrBlank()) { "HTTP $status 缺少跳转地址" }
                    uri = uri.resolve(location)
                    if (status == 303 || ((status == 301 || status == 302) && method == "POST")) method = "GET"
                    connection.disconnect()
                } else {
                    require(status in 200..299) { "HTTP $status (${uri.host})" }
                    return connection
                }
            } catch (e: Exception) {
                connection.disconnect()
                throw e
            }
        }
        error("网络请求跳转超过5次")
    }

    private fun extract(text: String, path: String): String {
        if (path.isBlank()) return text.also { require(it.isNotBlank()) }
        var value: Any = org.json.JSONTokener(text).nextValue()
        val normalized = path.trim().removePrefix("$.").removePrefix("$")
        val tokens = Regex("""([^.\[\]]+)|\[(\d+)\]""").findAll(normalized).toList()
        require(tokens.isNotEmpty()) { "JSON字段路径为空" }
        for (token in tokens) {
            value = if (token.groupValues[2].isNotEmpty()) {
                (value as JSONArray).get(token.groupValues[2].toInt())
            } else (value as JSONObject).get(token.groupValues[1])
        }
        require(value != JSONObject.NULL && value.toString().isNotBlank()) { "JSON字段为空" }
        return value.toString()
    }
}
