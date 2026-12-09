package com.aeonlab.toolkit.hooks.items.keywordreply

import android.content.Context
import com.aeonlab.toolkit.hooks.items.textvoice.AndroidTtsFileSynthesizer
import com.aeonlab.toolkit.utils.HLog
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/** 返回的临时文件由调用方拥有；合成失败回退文本。 */
internal class KeywordReplyTts(context: Context, private val plan: KeywordReplyTtsPolicy.Plan) {
    private val host = context.applicationContext ?: context
    private val system = AndroidTtsFileSynthesizer(host)
    private val online = com.aeonlab.toolkit.hooks.items.textvoice.BiliTextVoiceClient()
    private val client = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS).callTimeout(90, TimeUnit.SECONDS).build()
    private fun directory() = File(host.cacheDir, "keyword_reply_tts").apply { check(isDirectory || mkdirs()) }

    fun synthesize(text: String, valid: () -> Boolean): File? {
        val plain = KeywordReplyTtsPolicy.speakable(text)
        if (plain.isEmpty() || !valid()) return null
        val dir = File(directory(), java.util.UUID.randomUUID().toString()).apply { mkdirs() }
        var result: File? = null
        try {
            result = when (plan.engine) {
                KeywordReplyTtsPolicy.Engine.SYSTEM -> system.synthesize(
                    plain, "", plan.voice, 1f, false, File(dir, "voice.wav"))
                KeywordReplyTtsPolicy.Engine.MODULE_ONLINE -> {
                    val option = com.aeonlab.toolkit.hooks.items.textvoice.TextVoiceSettings.voiceOptions.firstOrNull { it.key == plan.voice }
                        ?: com.aeonlab.toolkit.hooks.items.textvoice.TextVoiceSettings.voiceOptions.first()
                    online.synthesize(plain, option.voiceId, 0, File(dir, "voice.mp3"))
                }
                KeywordReplyTtsPolicy.Engine.MS -> KeywordReplyEdgeTts.synthesize(plain, plan.voice, File(dir, "voice.mp3"), valid)
                else -> cloud(plain, dir, valid)
            }
            if (!valid()) { result = null; return null }
            return result
        } catch (error: Exception) {
            HLog.e("[AeonLab:KeywordReply] 语音合成失败", error)
            return null
        } finally {
            if (result == null) dir.deleteRecursively()
        }
    }

    /** 悟声/魔方/轩心云：先取音频地址再下载，扩展名按真实头部判定。 */
    private fun cloud(text: String, dir: File, valid: () -> Boolean): File? {
        val link = when (plan.engine) {
            KeywordReplyTtsPolicy.Engine.WUSHENG -> post(WUSHENG_URL, wushengBody(text), valid)
            KeywordReplyTtsPolicy.Engine.MOFANG -> post(MOFANG_URL, mofangBody(text), valid)
            KeywordReplyTtsPolicy.Engine.FA -> fa(text, valid)
            else -> null
        } ?: return null
        if (!valid()) return null
        val raw = File(dir, "voice.bin")
        val response = client.newCall(Request.Builder().url(link).get().build()).execute()
        if (!response.isSuccessful) return null
        response.use { body ->
            val stream = body.body?.byteStream() ?: return null
            raw.outputStream().use { output ->
                val buffer = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    if (!valid()) return null
                    val count = stream.read(buffer)
                    if (count <= 0) break
                    total += count
                    if (total > MAX_BYTES) return null
                    output.write(buffer, 0, count)
                }
            }
        }
        if (!raw.isFile || raw.length() == 0L) return null
        if (KeywordReplyMedia.detect(raw) != KeywordReplyMedia.Kind.AUDIO) return null
        val target = File(dir, "voice" + audioSuffix(raw))
        return if (raw.renameTo(target)) target else raw
    }

    private fun wushengBody(text: String): JSONObject = JSONObject().apply {
        put("voiceId", plan.voice)
        put("text", text)
        put("promptId", "default")
        put("preset", plan.preset)
        put("break_clone", true)
        put("language", "auto")
        put("vivid", plan.preset == "expressive")
        put("emo_switch", JSONArray().apply { repeat(5) { put(0) } })
        put("speechRate", 1)
        put("flash", false)
        put("stream", false)
        put("seed", -1)
        put("srt", false)
    }

    private fun mofangBody(text: String): JSONObject = JSONObject().apply {
        put("voiceId", plan.voice)
        put("text", text)
        put("emoVec", JSONArray().apply { repeat(8) { put(0) } })
    }

    /** 旧接口以 status=200 表示成功，非 200 重试一次后放弃。 */
    private fun post(url: String, body: JSONObject, valid: () -> Boolean): String? {
        for (attempt in 0 until 2) {
            if (!valid()) return null
            val response = client.newCall(Request.Builder().url(url)
                .addHeader("Authorization", "Bearer " + plan.token)
                .addHeader("Content-Type", "application/json")
                .post(body.toString().toRequestBody("application/json".toMediaType())).build()).execute()
            val text = response.use { it.body?.string().orEmpty() }
            if (!response.isSuccessful || text.isBlank()) continue
            val json = runCatching { JSONObject(text) }.getOrNull() ?: continue
            if (json.optInt("status", -1) != 200) continue
            val audio = json.optJSONObject("data")?.optString("audio").orEmpty()
            if (audio.isNotBlank()) return audio
        }
        return null
    }

    private fun fa(text: String, valid: () -> Boolean): String? {
        if (!valid()) return null
        val url = "https://www.yx520.ltd/API/wzzyy/api.php?voice=" + encode(plan.voice) +
            "&text=" + encode(text) + "&apikey=" + encode(plan.token)
        val response = client.newCall(Request.Builder().url(url).get().build()).execute()
        val body = response.use { it.body?.string().orEmpty() }
        if (!response.isSuccessful || body.isBlank()) return null
        return runCatching { JSONObject(body).optString("url") }.getOrNull()?.takeIf(String::isNotBlank)
    }

    private fun encode(value: String): String = java.net.URLEncoder.encode(value, "UTF-8")

    private fun audioSuffix(file: File): String {
        val head = file.inputStream().use { input -> ByteArray(4).also { input.read(it) } }
        val tag = String(head, Charsets.ISO_8859_1)
        return when {
            tag.startsWith("ID3") -> ".mp3"
            tag == "RIFF" -> ".wav"
            tag == "OggS" -> ".ogg"
            else -> ".mp3"
        }
    }

    companion object {
        private const val WUSHENG_URL = "https://v1.wusound.cn/api/tts/simple-generate"
        private const val MOFANG_URL = "https://peiyinmofang.com/api/open/v1/tts/simple-generate"
        private const val MAX_BYTES = 16L * 1024 * 1024
    }
}
