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
    data class Discovery(val template: String, val result: Result, val detail: DetailResult? = null,
        val verifiedTitle: String = "", val firstAudio: String = "")
    private val searchKeys = listOf("msg", "keyword", "query", "wd", "song", "songname", "music", "name", "text", "q", "all", "s", "input",
        "kw", "word", "keywords", "search", "searchterm", "search_text", "song_name", "music_name", "musicname", "songtitle")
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
        val input = secureEndpoint(raw.trim().substringBefore('#'))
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
            // ksyy 的 names 是带序号的歌名数组，播放链接只对应 n 指定的那一条。
            if (URL(input).path == "/API/ksyy/api.php" && normalized.none { it.first == "n" }) result += rebuild(normalized + ("n" to "1"))
            result += rebuild(normalized)
            for (extra in listOf(listOf("n" to "1"), listOf("n" to "1", "br" to "1"), listOf("a" to "10", "n" to "1"), listOf("type" to "json", "n" to "1"),
                listOf("format" to "json", "n" to "1"), listOf("tpl" to "json", "n" to "1"))) {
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
        if (parsed.path.isNullOrBlank() || parsed.path == "/") {
            if (host == "yx520.ltd" || host.endsWith(".yx520.ltd")) { result += preset("/API/kwyy/api.php?msg={keyword}&a=10&n=1"); result += preset("/API/kwyy/api.php?msg={keyword}&n=1") }
            if (host == "oiapi.net" || host.endsWith(".oiapi.net")) { result += preset("/api/Kuwo?msg={keyword}&n=1&br=1"); result += preset("/api/Kuwo?msg={keyword}&n=1") }
            if (host == "52vmy.cn" || host.endsWith(".52vmy.cn")) { result += preset("/api/music/qq?msg={keyword}&n=1"); result += preset("/api/music/qq?msg={keyword}&n=1&br=1") }
        }
        for (suffix in listOf("msg={keyword}&a=10&n=1&br=1", "msg={keyword}&a=10&n=1", "msg={keyword}&n=1&br=1", "msg={keyword}&n=1&br=1", "msg={keyword}&n=1", "msg={keyword}&limit=1", "msg={keyword}&num=1", "keyword={keyword}&n=1", "keyword={keyword}&limit=1", "query={keyword}&n=1", "query={keyword}&limit=1", "wd={keyword}&n=1", "wd={keyword}&limit=1", "name={keyword}&n=1", "name={keyword}&limit=1", "music={keyword}&n=1", "music={keyword}&limit=1", "q={keyword}&n=1", "q={keyword}&limit=1", "s={keyword}&n=1", "song={keyword}&n=1", "songname={keyword}&n=1", "input={keyword}&n=1", "text={keyword}&n=1", "msg={keyword}&type=json&n=1")) {
            result += rebuild(appendMissing(params, parameters("?$suffix")))
        }
        for (key in searchKeys) {
            result += rebuild(appendMissing(params, listOf(key to "{keyword}", "n" to "1")))
            if (key in listOf("msg", "keyword", "wd")) {
                result += rebuild(appendMissing(params, listOf(key to "{keyword}", "a" to "10", "n" to "1", "br" to "1")))
                result += rebuild(appendMissing(params, listOf(key to "{keyword}", "type" to "json", "n" to "1")))
            }
        }
        if (parsed.path.isNullOrBlank() || parsed.path == "/") {
            for (path in listOf("/API/kwyy/api.php?msg={keyword}&a=10&n=1", "/API/kwyy/api.php?msg={keyword}&n=1", "/API/kwyy/api.php?msg={keyword}&n=1&br=1", "/API/kwyy/api.php?msg={keyword}&limit=1", "/api/Kuwo?msg={keyword}&n=1&br=1", "/api/Kuwo?msg={keyword}&n=1", "/api/kuwo?msg={keyword}&n=1&br=1", "/api/kuwo?msg={keyword}&n=1", "/api/kuwo?wd={keyword}&n=1", "/api/Kuwo?wd={keyword}&n=1", "/api/music?msg={keyword}&n=1", "/api/music?keyword={keyword}&n=1", "/api/music?q={keyword}&n=1", "/music/kw.php?msg={keyword}&n=1", "/music/kw.php?msg={keyword}&a=10&n=1", "/kwyy/api.php?msg={keyword}&n=1", "/kwyy/api.php?msg={keyword}&a=10&n=1", "/api.php?msg={keyword}&n=1", "/api.php?wd={keyword}&n=1")) result += preset(path)
        }
        return result.toList()
    }
    internal class ParameterError(val body: String) : Exception("接口参数不完整")
    internal class Rejected(code: Int) : Exception(when (code) {
        429 -> "接口限流，请稍后再试"
        else -> "接口拒绝访问，请检查授权或提供有效的请求示例"
    })

    // 只采用缺参提示里的参数名。禁止采用服务端返回的 URL、密钥或任意参数值。
    private val missing = Regex("""(?i)缺少|缺失|必填|不能为空|未提供|请(?:输入|传入|填写|提供)|missing|required|must not be (?:null|empty)""")
    private val keyToken = Regex("""(?<![a-zA-Z0-9_])[a-zA-Z][a-zA-Z0-9_]{0,31}(?![a-zA-Z0-9_])""")
    private fun repair(candidate: String, raw: String, body: String): String? {
        if (body.length !in 1..16384) return null
        val json = runCatching { JSONObject(body) }.getOrNull()
        val text = if (json == null) body else listOf("message", "msg", "detail", "error", "errors", "hint", "missing")
            .mapNotNull { key -> json.opt(key)?.let { if (key == "missing") "missing $it" else it.toString() } }.joinToString(" ")
        if (!missing.containsMatchIn(text)) return null
        val keys = keyToken.findAll(text).map { it.value }.take(64).toList()
        val original = parameters(raw).map { it.first.lowercase() }.toSet()
        if (keys.any { it.lowercase() in setOf("token", "apikey", "api_key", "key", "sign", "signature", "secret", "access_token") && it.lowercase() !in original }) throw Rejected(401)
        val search = keys.firstOrNull { it.lowercase() in searchKeys && !(it.equals("msg", true) && text.contains("\"msg\":")) }
        val params = parameters(candidate).toMutableList()
        if (search != null && params.none { it.first == search }) {
            if (params.any { it.second == "{keyword}" && it.first.lowercase() in original }) return null
            params.removeAll { it.second == "{keyword}" }
            params += search to "{keyword}"
        }
        for (key in keys) {
            val value = when (key.lowercase()) {
                "n", "num", "index", "select", "choice", "no", "limit", "page", "size", "pagesize", "page_size", "br", "count", "rn" -> "1"
                "pn", "offset" -> "0"
                "a" -> "10"
                "format", "tpl", "output", "rtype", "rformat" -> "json"
                "type" -> if (text.contains("\"type\":")) continue else "json"
                else -> continue
            }
            if (params.none { it.first == key }) params += key to value
        }
        if (params == parameters(candidate) || params.none { it.second == "{keyword}" }) return null
        return candidate.substringBefore('?') + "?" + params.joinToString("&") { (k, v) ->
            encode(k) + "=" + if (v == "{keyword}") v else encode(v)
        }
    }

    /** 通过真实运行端重新查询，避免把固定单曲或一次性有效的路径保存成音源。 */
    fun discoverVerified(raw: String, suppliedKeyword: String, source: String, detailTemplate: String = "",
        request: (String) -> String, valid: () -> Boolean = { true }, audioCheck: ((String) -> Boolean)? = null): Discovery {
        val deadline = System.nanoTime() + 90_000_000_000L
        val current = { valid() && !Thread.currentThread().isInterrupted && System.nanoTime() < deadline }
        val found = discover(raw, suppliedKeyword, source, detailTemplate, request, current, audioCheck)
        val config = configuration(source, found.template, found.result)
        found.detail?.let {
            config.setProperty("api_detail_url_$source", detailTemplate)
            config.setProperty("api_detail_url_path_$source", it.urlPath)
            config.setProperty("api_detail_lyric_path_$source", it.lyricPath)
        }
        var rejected: Rejected? = null
        val provider = NativeMusicProvider { url, _, _ ->
            if (!current() || rejected != null) "" else try { request(url) } catch (e: Rejected) { rejected = e; "" }
        }
        for (word in listOf("搀扶", "偏爱", "稻香").filterNot { found.result.title.contains(it) }.take(2)) {
            require(current()) { "接口测试已取消或超时" }
            val track = provider.search(source, word, config, current)
            rejected?.let { throw it }
            require(current()) { "接口测试已取消或超时" }
            if (track != null && track.title.replace(" ", "").contains(word) && track.title != found.result.title &&
                track.playUrl != found.firstAudio &&
                (audioCheck?.invoke(track.playUrl) ?: NativeMusicProvider.audioPlayable(track.playUrl, current)) && current()) {
                return found.copy(verifiedTitle = track.title.take(120))
            }
        }
        error("换歌复测未通过，请确认接口支持按歌名搜索，或换一个完整请求示例")
    }

    /** 嗅探和实际点歌共用字段与二次取链实现；只有取到播放地址才允许保存。 */
    fun discover(raw: String, suppliedKeyword: String, source: String, detailTemplate: String = "",
        request: (String) -> String, valid: () -> Boolean = { true },
        audioCheck: ((String) -> Boolean)? = null): Discovery {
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
        val keywords = listOf(keyword, "偏爱", "稻香").distinct()
        val pending = java.util.ArrayDeque(candidates)
        val input = secureEndpoint(raw.trim().substringBefore('#'))
        if ("{keyword}" !in input && parameters(input).none { it.first.lowercase() in searchKeys } &&
            URL(input).path.length > 1) pending.addFirst(input)
        val seen = mutableSetOf<String>()
        var repairs = 0
        while (pending.isNotEmpty() && current()) {
            val candidate = pending.removeFirst()
            if (!seen.add(candidate)) continue
            for (testWord in keywords) {
                if (!valid() || Thread.currentThread().isInterrupted) error("接口测试已取消")
                if (System.nanoTime() >= deadline) break
                attempts++
                try {
                    var parameterError = false
                    val body = try { get(candidate.replace("{keyword}", encode(testWord))) }
                        catch (e: ParameterError) { parameterError = true; e.body }
                    val result = if (parameterError || "{keyword}" !in candidate) null else inspect(body, testWord, candidate)
                    if (result == null || !result.usable) {
                        lastError = result?.error ?: "接口参数不完整"
                        val fixed = if (repairs < 8) repair(candidate, input, body) else null
                        if (fixed != null && fixed !in seen) {
                            pending.addFirst(fixed)
                            repairs++
                            break
                        }
                        if (parameterError || "{keyword}" !in candidate) break
                        continue
                    }
                    var firstAudio = result.audio
                    var detail: DetailResult? = null
                    if (result.audio.isBlank()) {
                        val config = configuration(source, candidate, result)
                        if (detailTemplate.isNotBlank()) {
                            require(detailTemplate.contains("{id}")) { "详情接口链接需要包含 {id}" }
                            detail = inspectDetail(get(detailTemplate.replace("{id}", encode(result.identifier))))
                            require(detail.usable) { detail.error }
                            firstAudio = detail.url
                        } else {
                            require(result.resolver.isNotBlank()) { "搜索结果只有歌曲 ID，无法确定二次取链平台；可在高级选项补充详情接口" }
                            // 复用刚收到的搜索结果，再走实际运行端的二次取链，避免嗅探成功却无法点歌。
                            val searchUrl = candidate.replace("{keyword}", encode(testWord))
                            val track = NativeMusicProvider { url, _, current -> if (!current()) "" else if (url == searchUrl) body else get(url) }
                                .search(source, testWord, config, current)
                            if (track == null || !http(track.playUrl)) {
                                // 搜索接口可用但取不到播放地址，属于版权/取链问题，换歌名也不会变好。
                                lastError = "已识别${result.resolver}搜索结果，但二次取链失败，请检查音源或补充详情接口"
                                if (result.resolver == "kugou" && URL(candidate).host == "mobilecdn.kugou.com") pending.clear()
                                continue
                            }
                            firstAudio = track.playUrl
                        }
                    }
                    val playable = audioCheck?.invoke(firstAudio) ?: NativeMusicProvider.audioPlayable(firstAudio, current)
                    if (!current()) error("接口测试已取消或超时")
                    if (!playable) {
                        lastError = "播放地址未通过音频校验，请检查链接是否有效或返回了网页"
                        pending.clear()
                        break
                    }
                    return Discovery(candidate, result, detail, firstAudio = firstAudio)
                } catch (error: Rejected) {
                    throw error
                } catch (error: Exception) {
                    lastError = "接口请求或二次取链失败，请检查链接和参数"
                    if ("{keyword}" !in candidate) break
                }
            }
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
    // 两条已实测支持 HTTPS 的旧示例，保留端口、路径与用户参数的语义。
    internal fun secureEndpoint(raw: String): String {
        if (!raw.startsWith("http://", true)) return raw
        val url = runCatching { URL(raw) }.getOrNull() ?: return raw
        if (url.port != -1 || url.userInfo != null) return raw
        return when (url.host.lowercase() to url.path) {
            "www.kuwo.cn" to "/search/searchMusicBykeyWord", "www.yx520.ltd" to "/API/kwyy/api.php" ->
                "https:" + raw.substringAfter(':')
            else -> raw
        }
    }

    // yx520 的 name 是“专辑---歌手”列表，唯一播放链接取决于 n。不能跨行找同名歌手。
    internal fun numberedTrack(text: String, keyword: String, template: String): Pair<String, String>? {
        if (text.length !in 6..16384 || "---" !in text || keyword.isBlank()) return null
        val selected = parameters(template).firstOrNull { it.first == "n" }?.second ?: "1"
        val index = selected.toIntOrNull()?.takeIf { it in 1..999 } ?: return null
        val row = Regex("""\s*(\d{1,3})[.、]\s*(.*?)---(.+?)\s*""")
        val lines = text.lineSequence().filter(String::isNotBlank).take(101).toList()
        if (lines.size !in 1..100) return null
        val entries = lines.map { row.matchEntire(it)?.groupValues ?: return null }
        val entry = entries.singleOrNull { it[1].toInt() == index } ?: return null
        val artist = entry[3].trim().takeIf { it.length in 1..100 && !http(it) } ?: return null
        val label = entry[2].trim()
        val yx = runCatching { URL(template) }.getOrNull()?.let {
            it.host.lowercase() in setOf("yx520.ltd", "www.yx520.ltd") && it.path == "/API/kwyy/api.php"
        } == true
        val title = when {
            label.length <= 120 && label.contains(keyword, ignoreCase = true) -> label
            yx -> keyword.trim()
            else -> return null
        }
        return title to artist
    }

    // names 数组里的序号与请求的 n 一一对应，根级 url 只属于该序号那一条。
    internal fun selectedName(root: JSONObject, template: String): String? {
        val names = root.optJSONArray("names") ?: return null
        val n = (parameters(template).firstOrNull { it.first == "n" }?.second ?: "1").toIntOrNull() ?: return null
        if (n !in 1..999 || names.length() !in 1..1000) return null
        val prefix = Regex("""^\s*$n[.、．]\s*(.+)$""")
        return (0 until names.length()).mapNotNull { prefix.matchEntire(names.optString(it))?.groupValues?.get(1)?.trim() }
            .singleOrNull()?.takeIf { it.length in 1..160 }
    }
    /** 插件同款展平/评分；数组索引必须相同，禁止把两首歌的字段拼在一起。 */
    fun inspect(body: String, keyword: String, template: String = ""): Result {
        fun failure(message: String) = Result(emptyMap(), "", "", "", "", message)
        val root = runCatching { JSONTokener(body).nextValue() }.getOrNull()
            ?: return failure("返回内容不是有效 JSON")
        if (root is JSONObject && root.optJSONArray("names") != null && http(root.optString("url"))) {
            val name = selectedName(root, template) ?: return failure("未找到所选序号的歌曲，请检查 n 参数")
            if (!name.replace(" ", "").contains(keyword.replace(" ", ""), ignoreCase = true)) return failure("选中歌曲与测试歌名不符")
            return Result(mapOf("name" to "names", "url" to "url"), name, "", root.optString("url"), "")
        }
        if (root is JSONObject && root.optJSONArray("data")?.length() == 0 && root.optString("msg").equals("ok", true)) {
            return failure("接口返回空歌曲列表，请换歌名或稍后重试")
        }
        data class Leaf(val path: String, val text: String) {
            val lower get() = path.lowercase()
            val key get() = path.substringAfterLast('.').lowercase()
            val parent get() = path.substringBeforeLast('.', "")
            val record get() = Regex(".*\\[\\d+]").find(path)?.value.orEmpty()
        }
        val leaves = mutableListOf<Leaf>()
        var nodes = 0
        fun visit(value: Any?, prefix: String, depth: Int) {
            if (depth > 16 || ++nodes > 4000) return
            when (value) {
                is JSONObject -> value.keys().forEach { key ->
                    if (!key.contains('.') && !key.contains('[')) visit(value.opt(key), if (prefix.isBlank()) key else "$prefix.$key", depth + 1)
                }
                is JSONArray -> for (i in 0 until minOf(value.length(), 20)) visit(value.opt(i), "$prefix[$i]", depth + 1)
                null, JSONObject.NULL -> Unit
                else -> if (prefix.isNotBlank()) leaves += Leaf(prefix, value.toString().trim())
            }
        }
        visit(root, "", 0)
        fun normalized(text: String) = text.lowercase().replace(Regex("[\\s\\p{P}]+"), "")
        val wanted = normalized(keyword)
        fun songList(text: String) = text.length > 120 || text.contains("歌单") ||
            Regex("(?:^|[\\r\\n])\\s*\\d+[.、]\\s*.+").containsMatchIn(text)
        fun audio(leaf: Leaf): Boolean = http(leaf.text) &&
            !Regex("pic|cover|image|avatar|lyric|lrc|page|albumurl|album_url").containsMatchIn(leaf.lower) &&
            !Regex("(?i)\\.(jpg|jpeg|png|webp|gif)([?#]|$)").containsMatchIn(leaf.text) &&
            (Regex("(?i)\\.(mp3|flac|m4a|aac|ogg|wav|m3u8)([?#]|$)").containsMatchIn(leaf.text) ||
                Regex("url|play|audio|music|src").containsMatchIn(leaf.key))
        if (root is JSONObject) {
            val item = numberedTrack(root.optString("name"), keyword, template)
            val url = leaves.firstOrNull { it.path == "url" && audio(it) }
            if (item != null && url != null) {
                val fields = linkedMapOf("name" to "name", "url" to "url")
                leaves.firstOrNull { it.path in setOf("pic", "cover", "image") && http(it.text) }?.let { fields["pic"] = it.path }
                return Result(fields, item.first, item.second, url.text, "")
            }
        }
        val titles = leaves.mapNotNull { leaf ->
            val text = leaf.text
            if (text.isBlank() || http(text) || songList(text) || text.length > 120 ||
                Regex("lyric|lrc|message|msg|code|status|singer|artist|author").containsMatchIn(leaf.key)) return@mapNotNull null
            val match = wanted.isNotBlank() && normalized(text).let { it.contains(wanted) || wanted.contains(it) }
            val named = Regex("name|title|song|music").containsMatchIn(leaf.key)
            if (!named && !match) return@mapNotNull null
            val score = (if (match) 120 else 0) + (if (named) 40 else 0) + (if (text.length <= 30) 20 else 0) -
                (if (Regex("list|lyric|lrc").containsMatchIn(leaf.lower)) 60 else 0)
            leaf to score
        }.sortedByDescending { it.second }
        for ((title, _) in titles) {
            // Match the test song loosely like the plugin, accepting decorated titles and spaces.
            if (wanted.isNotBlank() && !normalized(title.text).let { it.contains(wanted) || wanted.contains(it) }) continue
            val related = leaves.filter { leaf ->
                leaf.record == title.record && (title.parent.isBlank() || leaf.path.startsWith(title.parent + "."))
            }
            fun best(predicate: (Leaf) -> Boolean, score: (Leaf) -> Int): Leaf? = related.filter(predicate).maxByOrNull(score)
            val url = best(::audio) { (if (it.parent == title.parent) 40 else 0) +
                (if (Regex("play|audio|music").containsMatchIn(it.key)) 80 else 0) +
                (if (Regex("(?i)\\.(mp3|flac|m4a|aac|ogg|wav|m3u8)([?#]|$)").containsMatchIn(it.text)) 120 else 0) }
            val singer = best({ it != title && it.text.isNotBlank() && !http(it.text) && it.text.length <= 100 &&
                Regex("singer|artist|author|nickname|creator").containsMatchIn(it.lower) }) {
                (if (it.parent == title.parent) 40 else 0) + (if (it.key in listOf("singer", "artist", "singername", "author")) 80 else 0)
            }
            val id = best({ it.text.isNotBlank() && it.key in listOf("hash", "rid", "musicrid", "id", "songid", "mid") }) {
                (if (it.parent == title.parent) 40 else 0) + (if (it.key in listOf("hash", "rid", "musicrid")) 80 else 0)
            }
            val keys = related.map { it.key }.toSet()
            val resolver = when {
                "musicrid" in keys || "rid" in keys || title.lower.contains("abslist") -> "kuwo"
                "hash" in keys || "sqhash" in keys || "album_audio_id" in keys || "audio_id" in keys || title.lower.startsWith("data.info[") -> "kugou"
                else -> ""
            }
            if (url == null && id == null) continue
            val fields = linkedMapOf("name" to title.path)
            singer?.let { fields["singer"] = it.path }; url?.let { fields["url"] = it.path }; id?.let { fields["id"] = it.path }
            best({ http(it.text) && Regex("pic|cover|image|albumpic|hts_mvpic").containsMatchIn(it.lower) }) { if (it.parent == title.parent) 40 else 0 }?.let { fields["pic"] = it.path }
            best({ it.text.isNotBlank() && Regex("lyric|lrc").containsMatchIn(it.lower) }) { if (it.parent == title.parent) 40 else 0 }?.let { fields["lyric"] = it.path }
            return Result(fields, title.text, singer?.text.orEmpty(), url?.text.orEmpty(),
                id?.text.orEmpty().let { if (resolver == "kuwo") it.removePrefix("MUSIC_") else it }, resolver = resolver)
        }
        return failure("未识别到测试歌曲的歌名与播放地址；请检查链接、测试歌名或高级字段")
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
