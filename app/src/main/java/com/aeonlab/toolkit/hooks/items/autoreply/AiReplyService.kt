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
    private val httpClient = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS).callTimeout(90, TimeUnit.SECONDS).build()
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
            val answer = if (config.stream) {
                callAiStream(config, request, current) ?: if (current()) callAiOnce(config, request, current) else null
            } else {
                callAiOnce(config, request, current) ?: if (current()) callAiStream(config, request, current) else null
            }.orEmpty().cleanAiText()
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
            else -> "流式、非流式都不可用"
        }
    }

    private fun callAiOnce(config: AutoReplyAiConfig, history: List<AiMessage>, valid: () -> Boolean = { true }): String? {
        if (!valid()) return null
        return runCatching {
            val body = aiRequestBody(config, history, false)
            val response = httpClient.newCall(
                Request.Builder()
                    .url(finalAiUrl(config))
                    .addHeader("Content-Type", "application/json")
                    .addHeader("Authorization", "Bearer ${config.apiKey}")
                    .post(body.toString().toRequestBody("application/json".toMediaType()))
                    .build()
            ).execute()
            response.use {
                val text = it.body?.string().orEmpty()
                if (!valid() || !it.isSuccessful || text.isBlank()) return@runCatching null
                JSONObject(text).optJSONArray("choices")
                    ?.optJSONObject(0)
                    ?.optJSONObject("message")
                    ?.optString("content")
                    ?.takeIf { value -> value.isNotBlank() }
            }
        }.onFailure { HLog.e("[AeonLab:AiReply] 智聊传输失败", it) }.getOrNull()
    }

    private fun callAiStream(config: AutoReplyAiConfig, history: List<AiMessage>, valid: () -> Boolean = { true }): String? {
        if (!valid()) return null
        return runCatching {
            val body = aiRequestBody(config, history, true)
            val response = httpClient.newCall(
                Request.Builder()
                    .url(finalAiUrl(config))
                    .addHeader("Content-Type", "application/json")
                    .addHeader("Authorization", "Bearer ${config.apiKey}")
                    .post(body.toString().toRequestBody("application/json".toMediaType()))
                    .build()
            ).execute()
            response.use {
                if (!valid() || !it.isSuccessful) return@runCatching null
                val reader = it.body?.byteStream()?.bufferedReader(Charsets.UTF_8) ?: return@runCatching null
                val out = StringBuilder()
                reader.use {
                    while (true) {
                        if (!valid()) return@runCatching null
                        val line = reader.readLine() ?: break
                        val data = line.trim().removePrefix("data:").trim()
                        if (data.isBlank() || data == line.trim() || data == "[DONE]") continue
                        val obj = runCatching { JSONObject(data) }.getOrNull() ?: continue
                        val choice = obj.optJSONArray("choices")?.optJSONObject(0) ?: continue
                        val delta = choice.optJSONObject("delta")
                        val piece = delta?.optString("content").orEmpty()
                        if (piece.isNotEmpty() && !piece.equals("null", ignoreCase = true)) out.append(piece)
                    }
                }
                out.toString().takeIf { value -> value.isNotBlank() }
            }
        }.onFailure { HLog.e("[AeonLab:AiReply] 智聊传输失败", it) }.getOrNull()
    }

    private fun aiRequestBody(config: AutoReplyAiConfig, history: List<AiMessage>, stream: Boolean): JSONObject {
        return JSONObject().apply {
            put("model", config.model)
            put("temperature", 0.7)
            put("stream", stream)
            put("messages", JSONArray().apply {
                history.forEach { msg ->
                    put(JSONObject().apply {
                        put("role", msg.role)
                        put("content", if (msg.images.isEmpty()) msg.content else JSONArray().apply {
                            put(JSONObject().put("type", "text").put("text", msg.content))
                            msg.images.forEach { url ->
                                put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", url)))
                            }
                        })
                    })
                }
            })
        }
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
        val path = config.apiPath.trim().ifBlank { AutoReplySettings.DEFAULT_AI_API_PATH }
        return base + if (path.startsWith("/")) path else "/$path"
    }

    private fun String.cleanAiText(): String = replace("\u0000", "")
        .replace(Regex("(?i)^null"), "")
        .replace(Regex("(?i)null$"), "")
        .trim()

}
