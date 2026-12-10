package com.aeonlab.toolkit.hooks.items.keywordreply
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
/** https://www.yx520.ltd/api_details.php?id=22：音色以数字 ID 提交。 */
internal object KeywordReplyFaVoices {
    private val client = OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build()
    fun load(): List<KeywordReplyVoiceCatalog.Voice> = client.newCall(
        Request.Builder().url("https://www.yx520.ltd/API/wzzyy/ys.php").build()
    ).execute().use { response ->
        check(response.isSuccessful) { "获取轩心云音色失败，HTTP ${response.code}" }
        KeywordReplyVoiceCatalog.parseFa(response.body?.string().orEmpty()).also {
            check(it.isNotEmpty()) { "轩心云未返回可用音色" }
        }
    }
}
