package com.aeonlab.toolkit.hooks.items.musicorder

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Properties

/** Conservative discovery: fields must belong to the same record; ambiguous results require correction. */
internal object MusicApiDiscovery {
    data class Result(val fields: Map<String, String>, val title: String, val singer: String,
        val audio: String, val identifier: String, val error: String = "", val resolver: String = "") {
        val usable get() = error.isBlank() && title.isNotBlank() && (audio.isNotBlank() || identifier.isNotBlank())
    }
    data class Discovery(val template: String, val result: Result, val detail: DetailResult? = null)
    private val searchKeys = listOf("msg", "keyword", "query", "wd", "song", "songname", "music", "name", "text", "q", "all", "s", "input")
    private fun parameters(raw: String): List<Pair<String, String>> = raw.substringBefore('#').substringAfter('?', "")
        .split('&').filter(String::isNotBlank).map { pair ->
            fun decode(v: String) = runCatching { URLDecoder.decode(v, "UTF-8") }.getOrDefault(v)
            decode(pair.substringBefore('=')) to decode(pair.substringAfter('=', ""))
        }
    fun testKeyword(raw: String, supplied: String = ""): String = supplied.trim().ifBlank {
        parameters(raw).firstOrNull { it.first.lowercase() in searchKeys && it.second.isNotBlank() && !it.second.contains('{') }
            ?.second ?: "偏爱"
    }
    /** 保留已有认证/平台参数；缺参数时才补常见搜索与选曲组合。 */
    fun templates(raw: String, keyword: String): List<String> {
        val input = raw.trim().substringBefore('#')
        require(http(input.replace("{keyword}", "test"))) { "请粘贴完整的 http 或 https 请求地址" }
        val params = parameters(input)
        require(params.none { (key, value) -> key.lowercase() in listOf("url", "link") && http(value) }) {
            "这条链接固定解析歌曲地址，请提供按歌名搜索的请求地址或示例"
        }
        val base = input.substringBefore('?')
        fun appendMissing(values: List<Pair<String, String>>, extra: List<Pair<String, String>>) = values + extra.filter { add -> values.none { it.first == add.first } }
        fun rebuild(values: List<Pair<String, String>>) = base + "?" + values.joinToString("&") { (key, value) ->
            encode(key) + "=" + if (value == "{keyword}") value else encode(value)
        }
        val result = linkedSetOf<String>()
        if (input.contains("{keyword}")) result += input
        val search = params.firstOrNull { it.first.lowercase() in searchKeys }
            ?: params.singleOrNull { it.second == keyword }
        if (search != null) {
            val normalized = params.map { if (it.first == search.first) it.first to "{keyword}" else it }
            result += rebuild(normalized)
            for (extra in listOf(listOf("n" to "1"), listOf("n" to "1", "br" to "1"), listOf("a" to "10", "n" to "1"), listOf("type" to "json", "n" to "1"))) {
                // 不覆盖用户示例里的已有参数。
                result += rebuild(normalized + extra.filter { add -> normalized.none { it.first == add.first } })
            }
            return result.toList()
        }
        if (result.isNotEmpty()) return result.toList()
        val parsed = URL(input)
        val origin = "${parsed.protocol}://${parsed.authority}"
        val host = parsed.host.lowercase()
        fun preset(path: String): String {
            val own = parameters(path)
            return origin + path.substringBefore('?') + "?" + (params + own.filter { add -> params.none { it.first == add.first } })
                .joinToString("&") { (key, value) -> encode(key) + "=" + if (value == "{keyword}") value else encode(value) }
        }
        if (host == "yx520.ltd" || host.endsWith(".yx520.ltd")) result += preset("/API/kwyy/api.php?msg={keyword}&a=10&n=1")
        if (host == "oiapi.net" || host.endsWith(".oiapi.net")) result += preset("/api/Kuwo?msg={keyword}&n=1&br=1")
        if (host == "52vmy.cn" || host.endsWith(".52vmy.cn")) result += preset("/api/music/qq?msg={keyword}&n=1")
        for (key in searchKeys) {
            result += rebuild(appendMissing(params, listOf(key to "{keyword}", "n" to "1")))
            if (key in listOf("msg", "keyword", "wd")) {
                result += rebuild(appendMissing(params, listOf(key to "{keyword}", "a" to "10", "n" to "1", "br" to "1")))
                result += rebuild(appendMissing(params, listOf(key to "{keyword}", "type" to "json", "n" to "1")))
            }
        }
        if (parsed.path.isNullOrBlank() || parsed.path == "/") {
            for (path in listOf("/API/kwyy/api.php?msg={keyword}&a=10&n=1", "/api/Kuwo?msg={keyword}&n=1", "/api/music?msg={keyword}&n=1", "/api.php?msg={keyword}&n=1")) result += preset(path)
        }
        return result.toList()
    }
    /** 嗅探和实际点歌共用字段与二次取链实现；只有取到播放地址才允许保存。 */
    fun discover(raw: String, suppliedKeyword: String, source: String, detailTemplate: String = "",
        request: (String) -> String, valid: () -> Boolean = { true }): Discovery {
        val keyword = testKeyword(raw, suppliedKeyword)
        require(keyword.length <= 160) { "测试歌名过长" }
        val candidates = templates(raw, keyword)
        val deadline = System.nanoTime() + 90_000_000_000L
        val current = { valid() && !Thread.currentThread().isInterrupted && System.nanoTime() < deadline }
        fun get(url: String): String {
            require(current()) { "接口测试已取消或超时" }
            val body = request(url)
            require(current()) { "接口测试已取消或超时" }
            return body
        }
        var lastError = "接口未返回可识别的歌曲"
        var attempts = 0
        for (candidate in candidates) {
            if (!valid() || Thread.currentThread().isInterrupted) error("接口测试已取消")
            if (System.nanoTime() >= deadline) break
            attempts++
            try {
                val body = get(candidate.replace("{keyword}", encode(keyword)))
                val result = inspect(body, keyword)
                if (!result.usable) { lastError = result.error; continue }
                var detail: DetailResult? = null
                if (result.audio.isBlank()) {
                    val config = configuration(source, candidate, result)
                    if (detailTemplate.isNotBlank()) {
                        require(detailTemplate.contains("{id}")) { "详情接口链接需要包含 {id}" }
                        detail = inspectDetail(get(detailTemplate.replace("{id}", encode(result.identifier))))
                        require(detail.usable) { detail.error }
                    } else {
                        require(result.resolver.isNotBlank()) { "搜索结果只有歌曲 ID，无法确定二次取链平台；可在高级选项补充详情接口" }
                        // 复用刚收到的搜索结果，再走实际运行端的二次取链，避免嗅探成功却无法点歌。
                        val searchUrl = candidate.replace("{keyword}", encode(keyword))
                        val track = NativeMusicProvider { url, _, current -> if (!current()) "" else if (url == searchUrl) body else get(url) }
                            .search(source, keyword, config, current)
                        require(track != null && http(track.playUrl)) { "已识别${result.resolver}搜索结果，但二次取链失败，请检查音源或补充详情接口" }
                    }
                }
                require(valid() && !Thread.currentThread().isInterrupted) { "接口测试已取消" }
                return Discovery(candidate, result, detail)
            } catch (error: Exception) { lastError = error.message ?: "接口请求失败" }
        }
        error("自动嗅探未通过（已尝试 $attempts 组请求）：$lastError")
    }

    fun template(raw: String, keyword: String, placeholder: String = "keyword"): String {
        val input = raw.trim()
        require(keyword.isNotBlank()) { "请填写链接中的测试歌名或歌曲 ID" }
        require(runCatching { URL(input.replace("{$placeholder}", "test")).let { it.protocol in listOf("http", "https") && it.host.isNotBlank() } }.getOrDefault(false)) { "请粘贴完整的 http 或 https 接口链接" }
        if (input.contains("{$placeholder}")) return input
        val base = input.substringBefore('?')
        val query = input.substringAfter('?', "")
        var found = 0
        val replaced = query.split('&').joinToString("&") { pair ->
            val value = pair.substringAfter('=', "")
            val decoded = runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
            if (decoded == keyword.trim()) { found++; pair.substringBefore('=') + "={$placeholder}" } else pair
        }
        require(found == 1) { "未能唯一识别歌名参数，请使用包含测试歌名的完整链接，或将参数值改为 {$placeholder}" }
        return "$base?$replaced"
    }
    fun inspect(body: String, keyword: String): Result {
        fun failure(message: String) = Result(emptyMap(), "", "", "", "", message)
        val root = runCatching { JSONTokener(body).nextValue() }.getOrNull()
            ?: return failure("返回内容不是有效 JSON")
        val candidates = mutableListOf<Result>()
        var nodes = 0
        fun visit(value: Any?, prefix: String, depth: Int) {
            if (depth > 16 || ++nodes > 4000) return
            when (value) {
                is JSONObject -> {
                    val leaves = value.keys().asSequence().toList().mapNotNull { key ->
                        val v = value.opt(key)
                        if (v == null || v === JSONObject.NULL || v is JSONObject || v is JSONArray || key.contains('.') || key.contains('[')) null
                        else Triple(key, if (prefix.isBlank()) key else "$prefix.$key", v.toString().trim())
                    }
                    fun pick(names: List<String>) = names.firstNotNullOfOrNull { name -> leaves.firstOrNull { it.first.equals(name, true) && it.third.isNotBlank() } }
                    val title = pick(listOf("songname", "song_name", "songName", "SONGNAME", "title", "name", "music_name"))
                    if (title != null && title.third.length <= 120 && !title.third.contains("歌单")) {
                        val singer = pick(listOf("singername", "singer", "artist", "author", "ARTIST"))
                        val audio = leaves.filter { http(it.third) && !Regex("(?i)(pic|cover|image|avatar|lyric|lrc|page)").containsMatchIn(it.first) && !Regex("(?i)\\.(jpg|jpeg|png|webp|gif)(\\?|$)").containsMatchIn(it.third) }
                            .sortedByDescending { if (Regex("(?i)\\.(mp3|flac|m4a|aac|ogg|wav)(\\?|$)").containsMatchIn(it.third)) 2 else if (it.first.lowercase() in listOf("url", "playurl", "play_url", "audio", "music", "music_url", "src")) 1 else 0 }
                            .firstOrNull { Regex("(?i)\\.(mp3|flac|m4a|aac|ogg|wav)(\\?|$)").containsMatchIn(it.third) || it.first.lowercase() in listOf("url", "playurl", "play_url", "audio", "music", "music_url", "src") }
                        val id = pick(listOf("hash", "rid", "MUSICRID", "id", "songid", "mid"))
                        val fields = linkedMapOf("name" to title.second)
                        singer?.let { fields["singer"] = it.second }
                        audio?.let { fields["url"] = it.second }
                        id?.let { fields["id"] = it.second }
                        pick(listOf("pic", "cover", "picurl", "picUrl", "cover_url", "hts_MVPIC", "albumpic"))?.let { fields["pic"] = it.second }
                        pick(listOf("lyric", "lrc"))?.let { fields["lyric"] = it.second }
                        val keys = leaves.map { it.first.lowercase() }.toSet()
                        val resolver = when {
                            "musicrid" in keys || "rid" in keys || prefix.contains("abslist", true) -> "kuwo"
                            "hash" in keys || "sqhash" in keys || "album_audio_id" in keys || "audio_id" in keys || prefix.startsWith("data.info[") -> "kugou"
                            else -> ""
                        }
                        val identifier = id?.third.orEmpty().let { if (resolver == "kuwo") it.removePrefix("MUSIC_") else it }
                        candidates += Result(fields, title.third, singer?.third.orEmpty(), audio?.third.orEmpty(), identifier, resolver = resolver)
                    }
                    value.keys().forEach { key -> if (!key.contains('.') && !key.contains('[')) visit(value.opt(key), if (prefix.isBlank()) key else "$prefix.$key", depth + 1) }
                }
                is JSONArray -> for (i in 0 until minOf(value.length(), 20)) visit(value.opt(i), "$prefix[$i]", depth + 1)
            }
        }
        visit(root, "", 0)
        val matching = candidates.filter { it.usable && (keyword.isBlank() || it.title.contains(keyword, true) || keyword.contains(it.title, true)) }
        return matching.firstOrNull() ?: failure(if (candidates.isEmpty()) "未识别到同一首歌曲的歌名与播放地址；请展开高级选项检查字段" else "返回歌曲与测试歌名不匹配，或缺少播放地址/歌曲 ID")
    }
    data class DetailResult(val url: String, val lyric: String = "", val urlPath: String = "", val lyricPath: String = "", val error: String = "") {
        val usable get() = error.isBlank() && http(url)
    }
    fun inspectDetail(body: String): DetailResult {
        val root = runCatching { JSONTokener(body).nextValue() }.getOrNull()
            ?: return DetailResult("", error = "详情接口返回内容不是有效 JSON")
        val urls = mutableListOf<Triple<String, String, String>>()
        val lyrics = mutableListOf<Pair<String, String>>()
        var nodes = 0
        fun visit(value: Any?, prefix: String, depth: Int) {
            if (depth > 16 || ++nodes > 4000) return
            when (value) {
                is JSONObject -> value.keys().forEach { key ->
                    val item = value.opt(key)
                    if (item == null || item === JSONObject.NULL || key.contains('.') || key.contains('[')) return@forEach
                    val path = if (prefix.isBlank()) key else "$prefix.$key"
                    if (item is JSONObject || item is JSONArray) visit(item, path, depth + 1)
                    else {
                        val text = item.toString().trim()
                        if (key.contains(Regex("(?i)lyric|lrc")) && text.isNotBlank()) lyrics += path to text
                        if (http(text) && !key.contains(Regex("(?i)pic|cover|image|avatar|lyric|lrc|page")) &&
                            !Regex("(?i)\\.(jpg|jpeg|png|webp|gif)(\\?|$)").containsMatchIn(text)) urls += Triple(path, text, key)
                    }
                }
                is JSONArray -> for (i in 0 until minOf(value.length(), 20)) visit(value.opt(i), "$prefix[$i]", depth + 1)
            }
        }
        visit(root, "", 0)
        val best = urls.filter { (_, url, key) ->
            Regex("(?i)\\.(mp3|flac|m4a|aac|ogg|wav)(\\?|$)").containsMatchIn(url) ||
                key.lowercase() in listOf("url", "playurl", "play_url", "audio", "music", "music_url", "src")
        }.sortedByDescending { (_, url, key) ->
            when {
                Regex("(?i)\\.(mp3|flac|m4a|aac|ogg|wav)(\\?|$)").containsMatchIn(url) -> 3
                key.lowercase() in listOf("url", "playurl", "play_url", "audio", "music", "music_url", "src") -> 2
                else -> 0
            }
        }.firstOrNull() ?: return DetailResult("", error = "详情接口未识别到播放地址字段")
        val lyric = lyrics.firstOrNull()
        return DetailResult(best.second, lyric?.second.orEmpty(), best.first, lyric?.first.orEmpty())
    }
    fun configuration(source: String, template: String, result: Result): Properties = Properties().apply {
        require(result.usable) { result.error }
        setProperty("api_url_$source", template)
        if (result.audio.isBlank() && result.identifier.isNotBlank()) {
            setProperty("api_type_$source", "二段式聚合详情型")
            if (result.resolver.isNotBlank()) setProperty("api_resolver_source_$source", result.resolver)
        }
        result.fields.forEach { (name, path) -> setProperty("api_${name}_path_$source", path) }
    }
    fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
    fun http(value: String): Boolean = runCatching { URL(value).let { it.protocol in listOf("http", "https") && it.host.isNotBlank() } }.getOrDefault(false)
}
