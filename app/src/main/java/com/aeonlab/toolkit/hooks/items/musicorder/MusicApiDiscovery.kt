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
        val audio: String, val identifier: String, val error: String = "") {
        val usable get() = error.isBlank() && title.isNotBlank() && (audio.isNotBlank() || identifier.isNotBlank())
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
                        val id = pick(listOf("hash", "rid", "id", "songid", "mid"))
                        val fields = linkedMapOf("name" to title.second)
                        singer?.let { fields["singer"] = it.second }
                        audio?.let { fields["url"] = it.second }
                        id?.let { fields["id"] = it.second }
                        pick(listOf("pic", "cover", "picurl", "picUrl", "cover_url"))?.let { fields["pic"] = it.second }
                        pick(listOf("lyric", "lrc"))?.let { fields["lyric"] = it.second }
                        candidates += Result(fields, title.third, singer?.third.orEmpty(), audio?.third.orEmpty(), id?.third.orEmpty())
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
        result.fields.forEach { (name, path) -> setProperty("api_${name}_path_$source", path) }
    }
    fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
    fun http(value: String): Boolean = runCatching { URL(value).let { it.protocol in listOf("http", "https") && it.host.isNotBlank() } }.getOrDefault(false)
}
