package com.aeonlab.toolkit.hooks.items.autoreply

import com.aeonlab.toolkit.utils.HLog
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/** 共用智聊传输与上下文，服务本身不启用监听、不执行微信发送。 */
internal object AiReplyService {
    private const val MAX_API_RESPONSE_CHARS = 2 * 1024 * 1024
    private const val MAX_MODELS = 500
    private val httpClient = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS).callTimeout(90, TimeUnit.SECONDS).build()
    // Interactive keyword requests get one bounded attempt; a timeout must not start another 90s call.
    private val keywordClient = httpClient.newBuilder().connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS).callTimeout(30, TimeUnit.SECONDS).build()
    private data class AiMessage(val role: String, val content: String, val images: List<String> = emptyList())
    private val histories = ConcurrentHashMap<String, MutableList<AiMessage>>()
    private val epoch = AtomicLong()
    private val historyLock = Any()

    fun clear() {
        synchronized(historyLock) {
            epoch.incrementAndGet()
            histories.clear()
        }
    }

    fun request(
        account: String, purpose: String, talker: String, config: AutoReplyAiConfig, question: String,
        imageUrls: List<String> = emptyList(), valid: () -> Boolean = { true }
    ): String {
        if (account.isBlank() || purpose.isBlank() || talker.isBlank() || question.isBlank() || !valid()) return ""
        // 图片只属于当次请求，不把大块 base64 长期留在文本历史中。识图使用独立 purpose/config。
        val images = imageUrls.toList()
        if (images.size > 4 || images.sumOf { it.length.toLong() } > 16L * 1024 * 1024 || images.any { !validImage(it) }) return ""
        val fingerprint = JSONObject().put("account", account).put("purpose", purpose).put("talker", talker)
            .put("base", config.apiBaseUrl).put("path", config.apiPath).put("model", config.model)
            .put("key", config.apiKey).put("prompt", config.systemPrompt).put("limit", config.contextLimit).toString()
        val key = MessageDigest.getInstance("SHA-256").digest(fingerprint.toByteArray())
            .joinToString("") { "%02x".format(it.toInt() and 255) }
        val generation: Long
        val history: MutableList<AiMessage>
        synchronized(historyLock) {
            generation = epoch.get()
            history = histories[key] ?: mutableListOf<AiMessage>().also {
                // 达到上限后新会话仅本次请求，不淘汰正在使用的会话锁。
                if (histories.size < 128 && config.contextLimit > 0) histories[key] = it
            }
        }
        synchronized(history) {
            val current = { epoch.get() == generation && valid() && !Thread.currentThread().isInterrupted }
            if (!current()) return ""
            val request = buildList {
                if (config.systemPrompt.isNotBlank()) add(AiMessage("system", config.systemPrompt))
                addAll(history.takeLast(config.contextLimit.coerceIn(0, 50) * 2))
                add(AiMessage("user", question, images))
            }
            val started = System.nanoTime()
            val keywordRequest = purpose.startsWith("keyword_")
            val answer = (if (keywordRequest) {
                // 机器人单次流式请求，避免非流式首包超时后再次请求积压队列。
                callAiStream(config, request, current, keywordClient).orEmpty()
            } else if (config.stream) {
                callAiStream(config, request, current) ?: if (current()) callAiOnce(config, request, current) else null
            } else {
                callAiOnce(config, request, current) ?: if (current()) callAiStream(config, request, current) else null
            }).orEmpty().cleanAiText()
            if (keywordRequest) HLog.i("[AeonLab:AiReply] 机器人请求完成 purpose=$purpose elapsedMs=${TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)} chars=${answer.length}")
            // 清空上下文时丢弃迟到结果，不能重建已清除的历史。
            if (!current()) return ""
            if (answer.isNotBlank() && config.contextLimit > 0) {
                history += AiMessage("user", question)
                history += AiMessage("assistant", answer)
                val keep = config.contextLimit.coerceIn(0, 50) * 2
                while (history.size > keep) history.removeAt(0)
            }
            return answer
        }
    }

    fun testAiConnectivity(config: AutoReplyAiConfig): String {
        if (config.apiKey.isBlank() || config.apiBaseUrl.isBlank() || config.model.isBlank()) {
            return "请先填写 API Key、API 地址和模型"
        }
        val history = listOf(
            AiMessage("system", config.systemPrompt.ifBlank { AutoReplySettings.DEFAULT_AI_SYSTEM_PROMPT }),
            AiMessage("user", "请只回复 OK")
        )
        val nonStreamOk = callAiOnce(config.copy(stream = false), history).orEmpty().isNotBlank()
        val streamOk = callAiStream(config.copy(stream = true), history).orEmpty().isNotBlank()
        return when {
            nonStreamOk && streamOk -> "流式、非流式都可用"
            nonStreamOk -> "非流式可用，流式不可用"
            streamOk -> "流式可用，非流式不可用"
            else -> "接口请求失败，请检查档案配置"
        }
    }

    fun listModels(config: AutoReplyAiConfig): List<String> {
        if (config.apiKey.isBlank() || config.apiBaseUrl.isBlank()) return emptyList()
        return runCatching {
            val response = httpClient.newCall(Request.Builder().url(modelsUrl(config.apiBaseUrl))
                .header("Authorization", "Bearer ${config.apiKey}").get().build()).execute()
            response.use {
                if (!it.isSuccessful) {
                    logHttpFailure(it.code, it.peekBody(4096).string(), config.apiKey)
                    return emptyList()
                }
                val text = readResponseText(it)
                if (text.length > MAX_API_RESPONSE_CHARS) return emptyList()
                val data = JSONObject(text).optJSONArray("data") ?: return emptyList()
                (0 until data.length()).mapNotNull { index -> data.optJSONObject(index)?.optString("id") }
                    .map(String::trim).filter(String::isNotEmpty).distinct().take(MAX_MODELS)
            }
        }.onFailure { HLog.e("[AeonLab:AiReply] 模型列表请求失败", it) }.getOrDefault(emptyList())
    }

    private fun callAiOnce(config: AutoReplyAiConfig, history: List<AiMessage>, valid: () -> Boolean = { true }, client: OkHttpClient = httpClient): String? {
        if (!valid()) return null
        return runCatching {
            val body = aiRequestBody(config, history, false)
            val response = executeAiRequest(config, body, valid, client)
            response.use {
                val text = readResponseText(it)
                if (!it.isSuccessful) { logHttpFailure(it.code, text, config.apiKey); return@runCatching null }
                if (!valid() || text.isBlank() || text.length > MAX_API_RESPONSE_CHARS) return@runCatching null
                val obj = JSONObject(text)
                (if (isResponses(config)) responseText(obj) else contentText(obj.optJSONArray("choices")?.optJSONObject(0)
                    ?.optJSONObject("message")?.opt("content"))).takeIf(String::isNotBlank)
            }
        }.onFailure { HLog.e("[AeonLab:AiReply] 智聊传输失败", it) }.getOrNull()
    }

    private fun callAiStream(config: AutoReplyAiConfig, history: List<AiMessage>, valid: () -> Boolean = { true }, client: OkHttpClient = httpClient): String? {
        if (!valid()) return null
        return runCatching {
            val body = aiRequestBody(config, history, true)
            val response = executeAiRequest(config, body, valid, client)
            response.use {
                if (!valid()) return@runCatching null
                if (!it.isSuccessful) { logHttpFailure(it.code, it.peekBody(4096).string(), config.apiKey); return@runCatching null }
                val reader = it.body?.byteStream()?.bufferedReader(Charsets.UTF_8) ?: return@runCatching null
                val out = StringBuilder()
                val responses = isResponses(config)
                reader.use {
                    while (true) {
                        if (!valid()) return@runCatching null
                        val line = reader.readLine() ?: break
                        val data = line.trim().removePrefix("data:").trim()
                        if (data.isBlank() || data == line.trim() || data == "[DONE]") continue
                        val obj = runCatching { JSONObject(data) }.getOrNull() ?: continue
                        if (responses) {
                            when (obj.optString("type")) {
                                "response.output_text.delta" -> out.append(obj.optString("delta"))
                                "response.completed" -> {
                                    val completed = obj.optJSONObject("response")
                                    if (completed == null || completed.optString("status", "completed") != "completed" || completed.has("error") && !completed.isNull("error")) return@runCatching null
                                    if (out.isEmpty()) out.append(responseText(completed))
                                    if (out.length > MAX_API_RESPONSE_CHARS) return@runCatching null
                                    return@runCatching out.toString().takeIf(String::isNotBlank)
                                }
                                "response.failed", "response.incomplete", "error" -> {
                                    logHttpFailure(200, obj.toString(), config.apiKey)
                                    return@runCatching null
                                }
                            }
                        } else {
                            val choice = obj.optJSONArray("choices")?.optJSONObject(0) ?: continue
                            val delta = choice.optJSONObject("delta")
                            val piece = contentText(delta?.opt("content") ?: choice.optJSONObject("message")?.opt("content"))
                            if (piece.isNotEmpty()) out.append(piece)
                        }
                        if (out.length > MAX_API_RESPONSE_CHARS) return@runCatching null
                    }
                }
                if (responses) null else out.toString().takeIf { value -> value.isNotBlank() }
            }
        }.onFailure { HLog.e("[AeonLab:AiReply] 智聊传输失败", it) }.getOrNull()
    }

    private fun executeAiRequest(config: AutoReplyAiConfig, body: JSONObject, valid: () -> Boolean, client: OkHttpClient): okhttp3.Response {
        fun execute() = client.newCall(Request.Builder().url(finalAiUrl(config))
            .header("Content-Type", "application/json").header("Authorization", "Bearer ${config.apiKey}")
            .post(body.toString().toRequestBody("application/json".toMediaType())).build()).execute()
        val response = execute()
        if (response.code == 400 && valid()) {
            val error = response.peekBody(4096).string()
            if (error.contains("temperature", true) &&
                listOf("unsupported", "not support", "not allowed", "unknown parameter", "invalid parameter", "only the default").any { error.contains(it, true) }) {
                response.close()
                body.remove("temperature")
                if (!valid()) throw java.io.IOException("请求已取消")
                return execute()
            }
        }
        return response
    }
    private fun readResponseText(response: okhttp3.Response): String {
        val reader = response.body?.charStream() ?: return ""
        return reader.use {
            val result = StringBuilder()
            val chunk = CharArray(8192)
            while (true) {
                val n = it.read(chunk)
                if (n < 0) break
                if (result.length + n > MAX_API_RESPONSE_CHARS) throw java.io.IOException("AI 响应超过大小限制")
                result.append(chunk, 0, n)
            }
            result.toString()
        }
    }
    private fun contentText(value: Any?): String = when (value) {
        is String -> value
        is JSONArray -> (0 until value.length()).mapNotNull { i ->
            val part = value.optJSONObject(i) ?: return@mapNotNull null
            if (part.optString("type") in setOf("text", "output_text")) part.optString("text") else null
        }.joinToString("")
        else -> ""
    }
    private fun logHttpFailure(code: Int, body: String, key: String) {
        val safe = if (key.isNotBlank()) body.replace(key, "[密钥已隐藏]") else body
        HLog.e("[AeonLab:AiReply] HTTP $code: ${safe.take(800)}")
    }
    private fun aiRequestBody(config: AutoReplyAiConfig, history: List<AiMessage>, stream: Boolean): JSONObject {
        return JSONObject().apply {
            put("model", config.model)
            put("temperature", 0.7)
            put("stream", stream)
            val responses = isResponses(config)
            if (responses) put("store", false)
            put(if (responses) "input" else "messages", JSONArray().apply {
                history.forEach { msg ->
                    put(JSONObject().apply {
                        put("role", msg.role)
                        put("content", if (msg.images.isEmpty()) msg.content else JSONArray().apply {
                            put(JSONObject().put("type", if (responses) "input_text" else "text").put("text", msg.content))
                            msg.images.forEach { url ->
                                put(if (responses) JSONObject().put("type", "input_image").put("image_url", url)
                                    else JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", url)))
                            }
                        })
                    })
                }
            })
        }
    }

    private fun isResponses(config: AutoReplyAiConfig): Boolean =
        java.net.URI(finalAiUrl(config)).path.orEmpty().trimEnd('/').endsWith("/responses", true)
    private fun responseText(obj: JSONObject): String {
        if (obj.optString("status") in setOf("failed", "incomplete", "cancelled") || obj.has("error") && !obj.isNull("error")) return ""
        val output = obj.optJSONArray("output") ?: return obj.optString("output_text")
        return (0 until output.length()).mapNotNull { index ->
            val item = output.optJSONObject(index) ?: return@mapNotNull null
            if (item.optString("type") == "message" && item.optString("role", "assistant") == "assistant") contentText(item.opt("content")) else null
        }.joinToString("")
    }
    private fun validImage(value: String): Boolean {
        if (value.isBlank() || value.length > 8 * 1024 * 1024) return false
        if (value.startsWith("data:image/")) {
            val comma = value.indexOf(',')
            if (comma < 0) return false
            val header = value.substring(0, comma)
            val data = value.substring(comma + 1)
            return header in setOf("data:image/jpeg;base64", "data:image/png;base64", "data:image/webp;base64", "data:image/gif;base64") &&
                data.isNotEmpty() && data.length % 4 == 0 && Regex("[A-Za-z0-9+/]+={0,2}").matches(data)
        }
        val uri = runCatching { java.net.URI(value) }.getOrNull() ?: return false
        return uri.scheme in setOf("https", "http") && !uri.host.isNullOrBlank() && uri.userInfo == null
    }

    private fun finalAiUrl(config: AutoReplyAiConfig): String {
        val base = config.apiBaseUrl.trim().trimEnd('/')
        val endpoint = config.apiPath.trim().trim('/').ifBlank { AutoReplySettings.DEFAULT_AI_API_PATH.trim('/') }
        // 完整接口地址直接使用；自定义网关前缀保留，不擅自补版本。
        if (base.endsWith("/chat/completions", true) || base.endsWith("/responses", true) || base.endsWith("/$endpoint", true)) return base
        val basePath = java.net.URI(base).path.orEmpty().trim('/')
        if (basePath.isEmpty() && endpoint in setOf("chat/completions", "responses")) return "$base/v1/$endpoint"
        val segments = endpoint.split('/')
        val overlap = (segments.size downTo 1).firstOrNull { basePath.endsWith(segments.take(it).joinToString("/")) } ?: 0
        return base + "/" + segments.drop(overlap).joinToString("/")
    }
    private fun modelsUrl(rawBase: String): String {
        val base = rawBase.trim().trimEnd('/').replace(
            Regex("/(chat/completions|completions|responses)$", RegexOption.IGNORE_CASE), "")
        return if (java.net.URI(base).path.isNullOrBlank() || java.net.URI(base).path == "/") "$base/v1/models" else "$base/models"
    }
    private fun String.cleanAiText(): String = replace("\u0000", "")
        .replace(Regex("(?i)^null"), "")
        .replace(Regex("(?i)null$"), "")
        .trim()

}
