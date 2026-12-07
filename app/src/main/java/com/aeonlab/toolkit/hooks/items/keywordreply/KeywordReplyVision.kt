package com.aeonlab.toolkit.hooks.items.keywordreply

import android.util.Base64
import com.aeonlab.toolkit.utils.HLog
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.Properties
import java.util.concurrent.TimeUnit

/** 识图调用：图片先做大小与格式校验再编码，失败返回 null 由调用方回退纯文本。 */
internal class KeywordReplyVision(config: Properties) {
    private val config = Properties().apply { putAll(config) }
    private val client = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS).callTimeout(90, TimeUnit.SECONDS).build()

    fun describe(path: String, valid: () -> Boolean): String? {
        val key = KeywordReplyVisionPolicy.apiKey(config)
        if (key.isEmpty() || !valid()) return null
        val file = File(path)
        if (!file.isFile || !file.canRead() || file.length() <= 0L || file.length() > MAX_BYTES) return null
        return runCatching {
            val base64 = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
            if (!valid()) return null
            val body = KeywordReplyVisionPolicy.body(config,
                config.getProperty("rai_vision_prompt", "").orEmpty(),
                KeywordReplyVisionPolicy.dataUrl(path, base64))
            val response = client.newCall(Request.Builder()
                .url(KeywordReplyVisionPolicy.endpoint(config))
                .addHeader("Authorization", "Bearer " + key)
                .addHeader("Content-Type", "application/json")
                .post(body.toString().toRequestBody("application/json".toMediaType())).build()).execute()
            val text = response.use { it.body?.string().orEmpty() }
            if (!response.isSuccessful || text.isBlank()) return null
            JSONObject(text).optJSONArray("choices")?.optJSONObject(0)
                ?.optJSONObject("message")?.optString("content")?.trim()?.takeIf(String::isNotBlank)
        }.onFailure { HLog.e("[AeonLab:KeywordReply] 识图请求失败", it) }.getOrNull()
    }

    companion object { private const val MAX_BYTES = 8L * 1024 * 1024 }
}