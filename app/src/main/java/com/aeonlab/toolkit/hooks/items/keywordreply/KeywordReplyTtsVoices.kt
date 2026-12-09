package com.aeonlab.toolkit.hooks.items.keywordreply
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit
/** 悟声官方 GET /api/voice，合成必须使用 idForGenerate。 */
internal object KeywordReplyTtsVoices {
    data class Voice(val id: String, val name: String)
    private val client = OkHttpClient.Builder().callTimeout(30, TimeUnit.SECONDS).build()
    fun load(token: String): List<Voice> {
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
                if (id.isBlank()) null else Voice(id, item.optString("name").ifBlank { "未命名音色" })
            }
        }
    }
}
