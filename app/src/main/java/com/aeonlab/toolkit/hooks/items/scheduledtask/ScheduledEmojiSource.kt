package com.aeonlab.toolkit.hooks.items.scheduledtask

import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder

internal data class ScheduledEmojiResult(val title: String, val url: String)
internal data class ScheduledEmojiPage(val items: List<ScheduledEmojiResult>, val hasNext: Boolean)

/** 只读取公开搜索页与图片，不执行网页脚本，不抓取全站。 */
internal object ScheduledEmojiSource {
    const val NAME = "斗图啦"
    const val HOME = "https://www.doutula.com/"
    private val imageHosts = setOf("img.doutupk.com", "img.doutula.com")
    private val attribute = Regex("""([\w:-]+)\s*=\s*(?:"([^"]*)"|'([^']*)')""")
    private val imageTag = Regex("""<img\b[^>]*>""", RegexOption.IGNORE_CASE)

    fun searchUrl(keyword: String, page: Int): String {
        require(keyword.isNotBlank() && keyword.length <= 40) { "请输入 1—40 字关键词" }
        require(page in 1..100) { "页码超出范围" }
        return HOME + "search?type=photo&more=1&keyword=" +
            URLEncoder.encode(keyword.trim(), "UTF-8") + "&page=" + page
    }

    fun search(keyword: String, page: Int, canceled: () -> Boolean): ScheduledEmojiPage =
        parse(read(searchUrl(keyword, page), 2 * 1024 * 1024, false, canceled).toString(Charsets.UTF_8), page)

    fun parse(html: String, page: Int): ScheduledEmojiPage {
        val found = LinkedHashMap<String, ScheduledEmojiResult>()
        for (tag in imageTag.findAll(html)) {
            val attrs = attribute.findAll(tag.value).associate { match ->
                match.groupValues[1].lowercase() to decode(match.groupValues[2].ifEmpty { match.groupValues[3] })
            }
            if (attrs["class"].orEmpty().split(Regex("\\s+")).none { it == "image_dtb" }) continue
            val address = sequenceOf("data-original", "data-src", "src", "data-backup")
                .mapNotNull { attrs[it] }.mapNotNull(::imageUrl).firstOrNull() ?: continue
            val title = attrs["alt"].orEmpty().trim().take(100).ifBlank { "网络表情" }
            found.putIfAbsent(address, ScheduledEmojiResult(title, address))
        }
        val next = page < 100 && Regex("""[?&]page=${page + 1}(?=[&"'\s>])""").containsMatchIn(decode(html))
        return ScheduledEmojiPage(found.values.take(100), next)
    }

    fun thumbnail(url: String, canceled: () -> Boolean): ByteArray {
        val address = imageUrl(url) ?: error("不是内置表情源的图片地址")
        return read(address, 2 * 1024 * 1024, true, canceled)
    }

    internal fun imageUrl(value: String): String? = runCatching {
        val uri = URI(if (value.startsWith("//")) "https:$value" else value)
        if (uri.scheme !in setOf("https", "http")) return null
        if (uri.host?.lowercase() !in imageHosts || uri.rawUserInfo != null) return null
        if (uri.port !in setOf(-1, 443, 80)) return null
        if (!uri.path.orEmpty().startsWith("/production/uploads/image/")) return null
        URI("https", null, uri.host.lowercase(), -1, uri.path, uri.query, null).toASCIIString()
    }.getOrNull()

    private fun read(url: String, limit: Int, image: Boolean, canceled: () -> Boolean): ByteArray {
        checkCanceled(canceled)
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("User-Agent", "Mozilla/5.0")
            connection.setRequestProperty("Referer", HOME)
            require(connection.responseCode in 200..299) { "表情源 HTTP ${connection.responseCode}" }
            if (image) {
                val type = connection.contentType.orEmpty().substringBefore(';').trim().lowercase()
                require(type.startsWith("image/")) { "预览不是图片" }
            }
            val started = System.nanoTime()
            connection.inputStream.use { input ->
                ByteArrayOutputStream().use { output ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        checkCanceled(canceled)
                        require(System.nanoTime() - started < 30_000_000_000L) { "表情源读取超时" }
                        val count = input.read(buffer)
                        if (count < 0) break
                        require(output.size() + count <= limit) { "表情源响应过大" }
                        output.write(buffer, 0, count)
                    }
                    require(output.size() > 0) { "表情源响应为空" }
                    return output.toByteArray()
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun checkCanceled(canceled: () -> Boolean) {
        if (canceled() || Thread.currentThread().isInterrupted) throw InterruptedException("表情搜索已取消")
    }

    private fun decode(value: String): String = value
        .replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
        .replace("&lt;", "<").replace("&gt;", ">")
}