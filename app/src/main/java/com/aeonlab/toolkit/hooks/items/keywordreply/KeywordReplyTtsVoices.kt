package com.aeonlab.toolkit.hooks.items.keywordreply
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit
/** 悟声官方 GET /api/voice，合成必须使用 idForGenerate。 */
internal object KeywordReplyTtsVoices {
    private val client = OkHttpClient.Builder().callTimeout(30, TimeUnit.SECONDS).build()
    fun microsoft(): List<KeywordReplyVoiceCatalog.Voice> = client.newCall(Request.Builder()
        .url("https://speech.platform.bing.com/consumer/speech/synthesize/readaloud/voices/list?trustedclienttoken=6A5AA1D4EAFF4E9FB37E23D68491D6F4")
        .build()).execute().use { response ->
        check(response.isSuccessful) { "获取微软音色失败，HTTP ${response.code}" }
        KeywordReplyVoiceCatalog.parseMicrosoft(response.body?.string().orEmpty()).also {
            check(it.isNotEmpty()) { "微软未返回可用音色" }
        }
    }
    fun load(token: String): List<KeywordReplyVoiceCatalog.Voice> {
        require(token.isNotBlank()) { "请先填写悟声密钥" }
        return client.newCall(Request.Builder().url("https://v1.wusound.cn/api/voice")
            .header("Authorization", "Bearer " + token.trim()).build()).execute().use { response ->
            check(response.isSuccessful) { "获取音色失败，HTTP ${response.code}" }
            val json = JSONObject(response.body?.string().orEmpty())
            check(json.optInt("status") == 200) { "悟声音色接口未返回成功，请检查密钥" }
            val data = json.optJSONArray("data") ?: return@use emptyList()
            (0 until data.length()).mapNotNull { index ->
                val item = data.optJSONObject(index) ?: return@mapNotNull null
                val id = item.optString("idForGenerate").trim()
                if (id.isBlank()) null else KeywordReplyVoiceCatalog.Voice(id, item.optString("name").ifBlank { "未命名音色" })
            }
        }
    }
}
