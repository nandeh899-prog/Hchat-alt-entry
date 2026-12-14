package com.aeonlab.toolkit.hooks.items.musicorder

import com.aeonlab.toolkit.utils.HLog
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.Properties

/** 六平台中非 QQ 的原生搜索与自定义字段映射。网络层可注入，回归不访问外部服务。 */
internal class NativeMusicProvider(
    private val transport: (String, Map<String, String>, () -> Boolean) -> String = ::getBounded
) {
    fun search(source: String, keyword: String, config: Properties = Properties(), valid: () -> Boolean = { true }): QQMusicTrack? {
        if (keyword.isBlank() || !valid()) return null
        val current = { valid() && !Thread.currentThread().isInterrupted }
        fun get(url: String, headers: Map<String, String> = emptyMap()): String {
            if (!current()) return ""
            val result = transport(url, headers, current)
            return if (current()) result else ""
        }
        fun optional(url: String): JSONObject? = runCatching { JSONObject(get(url)) }.getOrNull()
        fun track(id: String, title: String, singer: String, url: String, lyric: String = "", pic: String = "", landing: String = url): QQMusicTrack? {
            if (!current() || title.isBlank() || !httpUrl(url)) return null
            return QQMusicTrack(title, singer, id, url, lyric, pic.takeIf(::httpUrl).orEmpty(), landing)
        }
        return runCatching {
            val custom = config.getProperty("api_url_$source", "")
            if (custom.isNotBlank()) {
                val root = JSONTokener(get(custom.replace("{keyword}", encode(keyword)))).nextValue()
                fun field(name: String) = path(root, config.getProperty("api_${name}_path_$source", ""))
                val rawTitle = if (root is JSONObject && config.getProperty("api_name_path_$source") == "names" &&
                    root.optJSONArray("names") != null) MusicApiDiscovery.selectedName(root, custom) ?: return null else field("name")
                val numbered = MusicApiDiscovery.numberedTrack(rawTitle, keyword, custom)
                if (numbered == null && "---" in rawTitle && '\n' in rawTitle) return null
                val title = numbered?.first ?: rawTitle
                var url = field("url")
                var lyric = field("lyric")
                if (url.isBlank() && config.getProperty("api_type_$source") == "二段式聚合详情型") {
                    val resolver = config.getProperty("api_resolver_source_$source", source)
                    val id = when (resolver) {
                        "kugou" -> field("hash").ifBlank { field("id") }
                        "kuwo" -> field("rid").ifBlank { field("id") }.removePrefix("MUSIC_")
                        else -> field("id")
                    }
                    val detailTemplate = config.getProperty("api_detail_url_$source", "")
                    val resolved = if (detailTemplate.isNotBlank() && id.isNotBlank()) {
                        val detail = JSONTokener(get(detailTemplate.replace("{id}", encode(id)))).nextValue()
                        path(detail, config.getProperty("api_detail_url_path_$source", "")) to
                            path(detail, config.getProperty("api_detail_lyric_path_$source", ""))
                    } else resolve(resolver, id, ::get)
                    url = resolved?.first.orEmpty()
                    if (lyric.isBlank()) lyric = resolved?.second.orEmpty()
                }
                // 配置替换失败交回调用方决定回退，不伪装为其它平台的成功。
                val base = config.getProperty("api_name_path_$source", "").substringBeforeLast('.', "")
                fun sibling(vararg keys: String): String = keys.firstNotNullOfOrNull { key ->
                    path(root, if (base.isBlank()) key else "$base.$key").takeIf { it.isNotBlank() }
                }.orEmpty()
                val landing = field("landing").ifBlank { sibling("jumpurl", "jumpUrl", "songUrl", "webUrl", "link") }
                    .takeIf(::httpUrl).orEmpty().ifBlank { url }
                val pic = field("pic").ifBlank { sibling("picurl", "picUrl", "cover", "coverUrl") }
                val singer = numbered?.second ?: field("singer").ifBlank { sibling("singers.0.name", "artists.0.name", "artist") }
                return track("custom:$source", title, singer, url, lyric, pic, landing)
            }
            val query = encode(keyword)
            when (source) {
                "netease" -> {
                    val item = JSONObject(get("http://music.163.com//api/cloudsearch/pc/?type=1&limit=1&s=$query"))
                        .optJSONObject("result")?.optJSONArray("songs")?.optJSONObject(0) ?: return null
                    val id = item.optString("id")
                    val lyric = optional("http://music.163.com/api/song/media?id=${encode(id)}")?.optString("lyric").orEmpty()
                    track(id, item.optString("name"), names(item.optJSONArray("ar")), "https://api.qijieya.cn/meting/?server=netease&type=url&id=${encode(id)}",
                        lyric, item.optJSONObject("al")?.optString("picUrl").orEmpty(), "https://music.163.com/song?id=${encode(id)}")
                }
                "kuwo" -> {
                    val item = JSONObject(get("http://www.kuwo.cn/search/searchMusicBykeyWord?vipver=1&client=kt&ft=music&cluster=0&strategy=2012&encoding=utf8&rformat=json&mobi=1&issubtitle=1&show_copyright_off=1&pn=0&rn=1&all=$query"))
                        .optJSONArray("abslist")?.optJSONObject(0) ?: return null
                    val id = item.optString("MUSICRID").removePrefix("MUSIC_")
                    val resolved = resolve(source, id, ::get) ?: return null
                    var lyric = resolved.second
                    if (lyric.isBlank()) {
                        val lines = optional("http://m.kuwo.cn/newh5/singles/songinfoandlrc?musicId=${encode(id)}")
                            ?.optJSONObject("data")?.optJSONArray("lrclist")
                        lyric = (0 until (lines?.length() ?: 0)).joinToString("\n") { index ->
                            val line = lines!!.getJSONObject(index)
                            timestamp((line.optDouble("time", 0.0) * 1000).toLong()) + line.optString("lineLyric")
                        }
                    }
                    track(id, item.optString("SONGNAME").ifBlank { item.optString("name") }, item.optString("ARTIST").ifBlank { item.optString("artist") },
                        resolved.first, lyric, item.optString("hts_MVPIC").ifBlank { item.optString("albumpic") }, "https://www.kuwo.cn/play_detail/${encode(id)}")
                }
                "kugou" -> {
                    val item = JSONObject(get("http://mobilecdn.kugou.com/api/v3/search/song?format=json&showtype=1&page=1&pagesize=1&keyword=$query"))
                        .optJSONObject("data")?.optJSONArray("info")?.optJSONObject(0) ?: return null
                    val id = item.optString("hash")
                    val resolved = resolve(source, id, ::get) ?: return null
                    var lyric = resolved.second
                    if (lyric.isBlank()) {
                        val candidate = optional("http://lyrics.kugou.com/search?keyword=${encode(item.optString("songname"))}&duration=99999&hash=${encode(id)}")
                            ?.optJSONArray("candidates")?.optJSONObject(0)
                        if (candidate != null) {
                            val data = optional("http://lyrics.kugou.com/download?ver=1&client=pc&fmt=lrc&charset=utf8&id=${encode(candidate.optString("id"))}&accesskey=${encode(candidate.optString("accesskey"))}")?.optString("content").orEmpty()
                            lyric = runCatching { String(java.util.Base64.getDecoder().decode(data), Charsets.UTF_8) }.getOrDefault("")
                        }
                    }
                    track(id, item.optString("songname"), item.optString("singername"), resolved.first, lyric,
                        item.optJSONObject("trans_param")?.optString("union_cover").orEmpty().replace("{size}", "400"))
                }
                "migu" -> {
                    val headers = mapOf("channel" to "014X031")
                    val item = JSONObject(get("https://c.musicapp.migu.cn/v1.0/content/search_all.do?pageNo=1&pageSize=1&isCopyright=1&searchSwitch=%7B%22song%22%3A1%7D&text=$query", headers))
                        .optJSONObject("songResultData")?.optJSONArray("result")?.optJSONObject(0) ?: return null
                    val id = item.optString("contentId")
                    val copyright = item.optString("copyrightId").ifBlank { id }
                    val listen = JSONObject(get("https://c.musicapp.migu.cn/MIGUM3.0/strategy/listen-url/v2.4?resourceType=2&netType=01&scene=&toneFlag=PQ&contentId=${encode(id)}&copyrightId=${encode(copyright)}&lowerQualityContentId=${encode(id)}", headers))
                    val url = listen.optJSONObject("data")?.optString("url").orEmpty()
                    val pic = item.optJSONArray("imgItems")?.let { it.optJSONObject(it.length() - 1)?.optString("img") }.orEmpty()
                        .ifBlank { item.optString("img3").ifBlank { item.optString("img2").ifBlank { item.optString("img1") } } }
                    val lrcUrl = item.optString("lyricUrl")
                    track(id, item.optString("name").ifBlank { item.optString("songName") }, names(item.optJSONArray("singers") ?: item.optJSONArray("singerList")),
                        url, if (httpUrl(lrcUrl)) get(lrcUrl) else "", if (pic.isBlank() || httpUrl(pic)) pic else "https://d.musicapp.migu.cn/$pic")
                }
                "soda" -> {
                    val headers = sodaHeaders
                    val item = JSONObject(get("https://api.qishui.com/luna/pc/search/track?aid=386088&app_name=luna_pc&device_platform=windows&cursor=0&q=$query", headers))
                        .optJSONArray("result_groups")?.optJSONObject(0)?.optJSONArray("data")?.optJSONObject(0)?.optJSONObject("entity")?.optJSONObject("track") ?: return null
                    val id = item.optString("id")
                    val page = get("https://music.douyin.com/qishui/share/track?track_id=${encode(id)}")
                    val raw = Regex("_ROUTER_DATA\\s*=\\s*(\\{.*?\\});", RegexOption.DOT_MATCHES_ALL).find(page)?.groupValues?.get(1) ?: return null
                    val detail = JSONObject(raw).optJSONObject("loaderData")?.optJSONObject("track_page")?.optJSONObject("audioWithLyricsOption") ?: return null
                    val sentences = detail.optJSONObject("lyrics")?.optJSONArray("sentences")
                    val lyric = (0 until (sentences?.length() ?: 0)).joinToString("\n") { i ->
                        val sentence = sentences!!.getJSONObject(i)
                        timestamp(sentence.optLong("startMs")) + sentence.optJSONArray("words").let { words ->
                            (0 until (words?.length() ?: 0)).joinToString("") { words!!.getJSONObject(it).optString("text") }
                        }
                    }
                    track(id, item.optString("name"), names(item.optJSONArray("artists")), detail.optString("url").replace("%7C", "|").replace("%3D", "="), lyric,
                        item.optJSONObject("album")?.optJSONObject("url_cover")?.optJSONArray("urls")?.optString(0).orEmpty(), "https://music.douyin.com/qishui/share/track?track_id=${encode(id)}")
                }
                else -> null
            }
        }.onFailure { if (current()) HLog.e("[AeonLab:Music] $source 原生搜索失败", it) }.getOrNull()
    }

    private fun resolve(source: String, id: String, get: (String, Map<String, String>) -> String): Pair<String, String>? {
        if (id.isBlank()) return null
        val value = encode(id)
        val urls = when (source) {
            "kuwo" -> listOf("https://music.nxinxz.com/kw.php?id=$value&level=standard&type=json", "https://musicapi.haitangw.net/music/kw.php?id=$value&level=standard&type=json", "https://kw-api.cenguigui.cn/?id=$value&type=song&level=standard&format=json")
            "kugou" -> listOf("http://175.27.166.236/kgqq/kg.php?type=json&id=$value&level=standard", "https://music-api2.cenguigui.cn/?kg=&id=$value&type=song&format=json&level=standard", "https://trackercdn.kugou.com/i/v2/?cdnBackup=1&behavior=download&pid=1&cmd=21&appid=1001&hash=$value&key=" + MessageDigest.getInstance("MD5").digest((id + "kgcloudv2").toByteArray()).joinToString("") { "%02x".format(it.toInt() and 255) })
            "netease" -> return "https://api.qijieya.cn/meting/?server=netease&type=url&id=$value" to ""
            else -> emptyList()
        }
        for (url in urls) {
            val result = runCatching {
                val root = JSONObject(get(url, emptyMap()))
                val data = root.optJSONObject("data") ?: root
                val play = data.optJSONArray("url")?.optString(0) ?: data.optString("url")
                if (httpUrl(play)) play to data.optString("lyric") else null
            }.getOrNull()
            if (result != null) return result
        }
        return null
    }

    companion object {
        private val sodaHeaders = mapOf("User-Agent" to "LunaPC/3.0.0(290101097)", "X-Helios" to "SicAACJWDNiSHEX4DSBVXo3+TNXAHXt9Af6CkPaMTmSX1Jcg", "X-Medusa" to "GBR+aez8IZPMw6JSzT62GUzbH3GODwMBg7ZESAAAAQk/GduVkAZWRUCTX0SGSLVDDQ/gYOFKM/adGsI29F3FyR/OAoj+AK7fOY1Pe1po0w3w850g3Y0xvZOEl35RaWIynTM+dvmKmsQLoBG2LPT9eoaLqF8pi6MjvRdIJK8PMnnwDYrreh4OQ85zqzZdCFytOf6cXPH4NImgdUgBceuFfUtCN8ZdI3bRTDD28J8OxDK8vsWjdzimSPNTIe6C2EKel/U+PcqXfkbs/ZWCvHyxmqgrLfu5tHAtnXuEbQf6J53G8I6wdY8JQ5wm8+7o37XUiWC8FCB6y+09/aB9q4LTwNEMOlv50fAQg/bT9RgB6+7jF+7RXZyIuNkXAuJb2uZeBSzfJVvw6VITls5AFSOdNu376GqKGm4T6M8V9HzT2L8cW8smYgNG6HJPjd3iVVcv8fjeJeAGolEPMBbBvbAjJCSQAOY6jo/RGbRvOUsDyZgJ6fEp8ncjXIcK6Nw1GSPOv7AXWILqyt5sBpFDvPlpJTqih5TWbmWSEBc52+OPX2DJKknmz4qBPrRdJ7QvtxA5nrLDBjc3doDJa2iv1FE/7nUQoGJ5njCFw2BYfT9LE3kxDVUtWzmYLtxzkFGpuhGdAuRYSSC2LiCgbGcaqIkDrUpa2yaVZNimFJi3s08+OCUllT5aQQIh/mv02EEXGXi1IV7UCWqTNEdzjZrat6P2rNQbG0DYXvj3sbTJX8+7mS/c6LD5sWZ4UjKiVo4PMRknYHv3syjwX4VuvF49u/+fHYWtv72Y+buTO0iuGDxIiOk6kNElV895F40J6WpZ59nPpg7Qum8ndQHko5xqtdAXIB/l//3/v+/3//8AAA==")
        private fun encode(value: String) = URLEncoder.encode(value, "UTF-8")
        private fun names(items: JSONArray?) = (0 until (items?.length() ?: 0)).joinToString(", ") { items!!.getJSONObject(it).optString("name") }
        private fun timestamp(ms: Long): String = String.format(Locale.ROOT, "[%02d:%02d.%03d]", ms.coerceAtLeast(0) / 60000, ms.coerceAtLeast(0) % 60000 / 1000, ms.coerceAtLeast(0) % 1000)
        private fun httpUrl(value: String): Boolean = runCatching { URL(value).let { it.protocol in setOf("http", "https") && it.host.isNotBlank() } }.getOrDefault(false)

        internal fun path(root: Any?, path: String): String {
            if (path.isBlank()) return ""
            val parts = path.replace(Regex("\\[(\\d+)]"), ".$1").removePrefix(".").split('.')
            var value: Any? = root
            for (part in parts) {
                value = when (val current = value) {
                    is JSONObject -> current.opt(part)
                    is JSONArray -> part.toIntOrNull()?.let { current.opt(it) }
                    else -> null
                }
                if (value == null || value === JSONObject.NULL) return ""
            }
            return if (value is JSONObject || value is JSONArray) "" else value.toString()
        }

        internal fun getBounded(url: String, headers: Map<String, String>, valid: () -> Boolean): String =
            fetch(url, headers, false, valid)

        internal fun getForDiscovery(url: String, valid: () -> Boolean): String = fetch(url, emptyMap(), true, valid)

        /** 播放地址必须真的返回音频；HTML 跳转页或错误页不能当作可播放链接。 */
        internal fun audioPlayable(url: String, valid: () -> Boolean): Boolean {
            if (!valid() || !httpUrl(url)) return false
            var target = URL(MusicApiDiscovery.secureEndpoint(url))
            for (hop in 0..3) {
                if (!valid()) return false
                val connection = target.openConnection() as HttpURLConnection
                try {
                    connection.instanceFollowRedirects = false
                    connection.connectTimeout = 10_000
                    connection.readTimeout = 10_000
                    connection.setRequestProperty("User-Agent", "Mozilla/5.0")
                    connection.setRequestProperty("Range", "bytes=0-15")
                    val code = connection.responseCode
                    if (code in listOf(301, 302, 303, 307, 308)) {
                        val next = URL(target, connection.getHeaderField("Location") ?: return false)
                        val upgrade = target.protocol == "http" && next.protocol == "https" &&
                            target.port in listOf(-1, 80) && next.port in listOf(-1, 443)
                        if (next.userInfo != null || !next.host.equals(target.host, true) ||
                            !upgrade && (target.protocol != next.protocol || target.port != next.port)) return false
                        target = next
                        continue
                    }
                    if (code !in 200..299) return false
                    val type = connection.contentType.orEmpty().substringBefore(';').lowercase()
                    if (type.startsWith("text/") || type.contains("html") || type.contains("json")) return false
                    val head = connection.inputStream.use { stream ->
                        val bytes = ByteArray(16)
                        var count = 0
                        while (count < bytes.size && valid()) {
                            val n = stream.read(bytes, count, bytes.size - count)
                            if (n <= 0) break
                            count += n
                        }
                        bytes.copyOf(count)
                    }
                    if (head.size < 4) return false
                    val text = head.toString(Charsets.ISO_8859_1).trimStart()
                    if (text.startsWith("<") || text.startsWith("{") || text.startsWith("[")) return false
                    return type.startsWith("audio/") || type.startsWith("video/") || type.contains("octet-stream") ||
                        type.contains("mpegurl") || type.isBlank()
                } catch (error: Exception) {
                    return false
                } finally { connection.disconnect() }
            }
            return false
        }

        private fun fetch(url: String, headers: Map<String, String>, discovery: Boolean, valid: () -> Boolean): String {
            if (!valid() || !httpUrl(url)) return ""
            var target = URL(MusicApiDiscovery.secureEndpoint(url))
            for (hop in 0..3) {
                if (!valid()) return ""
                val connection = target.openConnection() as HttpURLConnection
                try {
                    connection.instanceFollowRedirects = false
                    connection.connectTimeout = 15_000
                    connection.readTimeout = 20_000
                    connection.setRequestProperty("User-Agent", "Mozilla/5.0")
                    headers.forEach { (key, value) -> connection.setRequestProperty(key, value) }
                    val code = connection.responseCode
                    if (code in listOf(301, 302, 303, 307, 308)) {
                        val next = URL(target, connection.getHeaderField("Location") ?: return "")
                        val upgrade = target.protocol == "http" && next.protocol == "https" &&
                            target.port in listOf(-1, 80) && next.port in listOf(-1, 443)
                        if (next.userInfo != null || !next.host.equals(target.host, true) ||
                            !upgrade && (target.protocol != next.protocol || target.port != next.port)) return ""
                        target = next
                        continue
                    }
                    if (!valid()) return ""
                    val hint = discovery && (code == 400 || code == 422)
                    if (discovery && code in listOf(401, 403, 429)) throw MusicApiDiscovery.Rejected(code)
                    if (!hint && code !in 200..299) return ""
                    val limit = if (hint) 16 * 1024 else 4 * 1024 * 1024
                    if (connection.contentLengthLong > limit) return ""
                    val stream = if (hint) connection.errorStream ?: return "" else connection.inputStream
                    stream.use { input ->
                        val output = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        while (valid()) {
                            val read = input.read(buffer)
                            if (read < 0) {
                                if (!valid()) return ""
                                val body = output.toString("UTF-8")
                                if (hint) throw MusicApiDiscovery.ParameterError(body)
                                return body
                            }
                            if (output.size() + read > limit) return ""
                            output.write(buffer, 0, read)
                        }
                        return ""
                    }
                } finally { connection.disconnect() }
            }
            return ""
        }
    }
}