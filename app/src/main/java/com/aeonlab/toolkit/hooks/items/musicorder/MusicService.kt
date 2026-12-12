package com.aeonlab.toolkit.hooks.items.musicorder

import android.content.Context
import android.media.MediaMetadataRetriever
import com.aeonlab.toolkit.hooks.api.core.WeChatApis
import com.aeonlab.toolkit.utils.HLog
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Properties
import java.util.Locale

/** 同步音乐服务，不安装监听、不依赖独立点歌开关。返回实际发送结果。 */
internal class MusicService(context: Context, private val providers: NativeMusicProvider = NativeMusicProvider(),
    private val girlEndpoint: String = "http://www.yx520.ltd/API/girlfc/api.php") {
    enum class Platform { QQ, NETEASE, KUGOU, KUWO, QISHUI, MIGU }
    data class Result(val cardSent: Boolean = false, val voiceSent: Boolean = false, val error: String = "") {
        val sent: Boolean get() = cardSent || voiceSent
    }
    private val hostContext = context.applicationContext ?: context
    private val settings = QQMusicOrderSettings(context)
    private val client = QQMusicClient { settings.qqUin() }
    private fun logError(message: String, error: Throwable?) {
        if (error == null) HLog.e("[AeonLab:Music] $message") else HLog.e("[AeonLab:Music] $message", error)
    }

    internal fun configuredPlatform(): Platform = when (settings.musicConfig().getProperty("music_default_source", "kugou")) {
        "qq" -> Platform.QQ
        "netease" -> Platform.NETEASE
        "kuwo" -> Platform.KUWO
        "soda" -> Platform.QISHUI
        "migu" -> Platform.MIGU
        else -> Platform.KUGOU
    }
    fun send(talker: String, sender: String, keyword: String, platform: Platform = Platform.QQ,
             card: Boolean = true, voice: Boolean = false, customSinger: String? = null, config: Properties = Properties(),
             allowFallback: Boolean = true, valid: () -> Boolean = { true }): Result {
        if (talker.isBlank() || keyword.isBlank() || !valid()) return Result(error = "目标或请求已失效")
        if (!card && !voice) return Result(error = "请至少开启音乐卡片或歌曲语音发送")
        val snapshot = settings.musicConfig(config)
        val preferred = if (platform == Platform.QISHUI) "soda" else platform.name.lowercase(Locale.ROOT)
        val candidates = MusicSourcePolicy.candidates(snapshot, preferred, allowFallback)
        if (candidates.isEmpty()) return Result(error = "没有已启用的音源平台")
        var result = Result(error = "未搜到可用歌曲")
        for (source in candidates) {
            if (!valid() || Thread.currentThread().isInterrupted) return Result(error = "请求已取消")
            val target = if (source == "soda") Platform.QISHUI else Platform.valueOf(source.uppercase(Locale.ROOT))
            HLog.i("[AeonLab:Music] 尝试音源 source=$source keyword=$keyword")
            result = sendOne(talker, sender, keyword, target, card, voice, customSinger, snapshot, valid)
            // 卡片调用失败不跨源重发，避免微信已接收但返回失败导致重复交付。
            if (result.sent || result.error.contains("卡片发送失败")) return result
            HLog.i("[AeonLab:Music] 音源未完成 source=$source reason=${result.error}")
        }
        return result
    }
    private fun sendOne(talker: String, sender: String, keyword: String, platform: Platform,
             card: Boolean, voice: Boolean, customSinger: String?, config: Properties,
             valid: () -> Boolean): Result {
        if (talker.isBlank() || keyword.isBlank() || !valid()) return Result(error = "目标或请求已失效")
        if (!card && !voice) return Result(error = "请至少开启音乐卡片或歌曲语音发送")
        return runCatching {
            val source = if (platform == Platform.QISHUI) "soda" else platform.name.lowercase(Locale.ROOT)
            val snapshot = config
            val custom = snapshot.getProperty("api_url_$source", "").isNotBlank()
            val voiceOnlyUnsupported = voice && !card && custom && snapshot.getProperty("api_voice_state_$source") == "fail" &&
                !(snapshot.getProperty("api_type_$source") == "二段式聚合详情型" && snapshot.getProperty("api_resolver_source_$source", source) == "kugou")
            if (voiceOnlyUnsupported) return Result(error = "该接口仅支持音乐卡片")
            val configuredTrack = if (custom) providers.search(source, keyword, snapshot, valid) else null
            if (!valid()) return Result(error = "请求已取消")
            // 旧配置的自定义接口不可用时，仍尝试本平台内置源；不能跳过当前平台或伪装成功。
            val builtinConfig = Properties().apply { putAll(snapshot); remove("api_url_$source") }
            HLog.i("[AeonLab:Music] 搜索完成 configured=${configuredTrack != null}")
            val track = configuredTrack ?: if (platform != Platform.QQ) {
                providers.search(source, keyword, builtinConfig, valid) ?: return Result(error = "未搜到可用歌曲")
            } else when (val result = client.search(keyword)) {
                is QQMusicSearchResult.Success -> result.track
                QQMusicSearchResult.NotFound -> return Result(error = "未搜到")
                QQMusicSearchResult.Unavailable -> return Result(error = "获取失败，可能是版权限制或数字专辑")
            }
            HLog.i("[AeonLab:Music] 曲目信息已就绪 platform=$platform")
            if (!valid()) return Result(error = "请求已取消")
            val sentCard = if (card) {
                val singer = resolveSinger(talker, sender, customSinger, track.singer)
                val albumUrl = if (settings.replaceCoverWithAvatar()) {
                    WeChatApis.contact().contacts()?.getAvatarUrl(sender, true).orEmpty().ifBlank { track.coverUrl }
                } else track.coverUrl
                val thumbData = downloadThumb(albumUrl.replace("R500x500", "R300x300"), valid)
                HLog.i("[AeonLab:Music] 封面处理完成 bytes=${thumbData?.size ?: 0}")
                val result = valid() && WeChatApis.interaction().media()?.shareMusicWithMetadata(
                    talker, track.title, singer, track.landingUrl, track.playUrl,
                    track.lyric.ifBlank { "[99:99.99]暂无歌词" }, albumUrl, thumbData, settings.appId()) == true
                HLog.i("[AeonLab:Music] 微信卡片接口返回 sent=$result")
                result
            } else false
            HLog.i("[AeonLab:Music] 卡片阶段结束 card=$card sent=$sentCard voice=$voice")
            val sentVoice = voice && valid() && sendTrackAsVoice(talker, track, valid)
            HLog.i("[AeonLab:Music] 歌曲语音阶段结束 requested=$voice sent=$sentVoice")
            val error = when {
                card && !sentCard && voice && !sentVoice -> "音乐卡片和歌曲语音发送失败"
                card && !sentCard -> "音乐卡片发送失败"
                voice && !sentVoice -> "歌曲语音发送失败"
                else -> ""
            }
            Result(sentCard, sentVoice, error)
        }.onFailure { logError("音乐处理异常", it) }.getOrElse { Result(error = "处理失败") }
    }

    fun sendGirlVoice(talker: String, keyword: String, valid: () -> Boolean): Result {
        if (talker.isBlank() || keyword.isBlank() || !valid() || Thread.currentThread().isInterrupted)
            return Result(error = "目标或请求已失效")
        var connection: HttpURLConnection? = null
        return try {
            val endpoint = URL(girlEndpoint + "?id=" + java.net.URLEncoder.encode(keyword, "UTF-8") + "&msg=jump")
            connection = endpoint.openConnection() as HttpURLConnection
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.instanceFollowRedirects = false
            val status = connection.responseCode
            if (!valid() || Thread.currentThread().isInterrupted) return Result(error = "请求已取消")
            val address = when (status) {
                301, 302, 303, 307, 308 -> connection.getHeaderField("Location").orEmpty()
                200 -> {
                    val bytes = connection.inputStream.use { input ->
                        val output = ByteArrayOutputStream()
                        val buffer = ByteArray(4096)
                        while (output.size() <= 64 * 1024) {
                            if (!valid() || Thread.currentThread().isInterrupted) return Result(error = "请求已取消")
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                        }
                        output.toByteArray()
                    }
                    if (bytes.size > 64 * 1024) return Result(error = "女声接口响应过大")
                    val body = String(bytes, Charsets.UTF_8).trim()
                    if (body.startsWith("{")) org.json.JSONObject(body).optString("url") else body
                }
                else -> return Result(error = "女声接口不可用")
            }
            if (address.isBlank() || !valid()) return Result(error = "女声链接为空或请求已取消")
            val audio = URL(endpoint, address)
            if (audio.protocol !in listOf("http", "https")) return Result(error = "女声链接无效")
            val sent = sendTrackAsVoice(talker, QQMusicTrack(keyword, "女声", "", audio.toString(), "", "", ""), valid)
            Result(voiceSent = sent, error = if (sent) "" else "女声发送失败")
        } catch (error: Exception) {
            logError("女声处理异常", error)
            Result(error = "女声处理失败")
        } finally { connection?.disconnect() }
    }

    private fun sendTrackAsVoice(talker: String, track: QQMusicTrack, valid: () -> Boolean): Boolean {
        val voiceApi = WeChatApis.media()?.voices()
        if (voiceApi == null || !voiceApi.canSendSilently()) {
            return false
        }
        val cacheDir = File(hostContext.cacheDir, VOICE_CACHE_DIR)
        if ((!cacheDir.isDirectory && !cacheDir.mkdirs()) || !cacheDir.canWrite()) {
            return false
        }
        val target = File(cacheDir, "qq_music_${System.currentTimeMillis()}_${System.nanoTime()}${audioSuffix(track.playUrl)}")
        val part = File(target.absolutePath + ".part")
        return try {
            downloadAudio(track.playUrl, part, target, valid) &&
                valid() && voiceApi.send(talker, target.absolutePath)
        } finally {
            deleteFile(part)
            deleteFile(target)
        }
    }

    private fun resolveSinger(talker: String, sender: String, customSinger: String?, sourceSinger: String): String {
        if (!customSinger.isNullOrBlank()) return customSinger
        if (settings.customSingerEnabled() && settings.defaultSinger().isNotBlank()) return settings.defaultSinger()
        if (settings.replaceSingerWithNickname() && sender.isNotBlank()) {
            val contacts = WeChatApis.contact().contacts()
            val contact = contacts?.getContact(sender)
            val nickname = if (isGroup(talker)) {
                WeChatApis.contact().chatrooms()?.getRoomDisplayName(talker, sender).orEmpty()
                    .ifBlank { contacts?.getGroupMemberDisplayName(talker, sender).orEmpty() }
            } else {
                ""
            }.ifBlank { contact?.remarkName.orEmpty() }
                .ifBlank { contact?.nickname.orEmpty() }
            if (nickname.isNotBlank() && nickname != sender) return nickname + settings.nicknameSuffix()
        }
        return sourceSinger
    }

    private fun downloadThumb(url: String, valid: () -> Boolean): ByteArray? {
        if (url.isBlank() || !valid()) return null
        var connection: HttpURLConnection? = null
        return runCatching {
            connection = URL(url).openConnection() as HttpURLConnection
            connection?.connectTimeout = 10_000
            connection?.readTimeout = 10_000
            connection?.instanceFollowRedirects = true
            connection?.setRequestProperty("User-Agent", "MicroMessenger Client")
            val responseCode = connection?.responseCode ?: return@runCatching null
            if (responseCode !in 200..299) return@runCatching null
            connection?.inputStream?.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    if (!valid()) return@use null
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > MAX_THUMB_BYTES) return@use null
                    output.write(buffer, 0, read)
                }
                output.toByteArray()
            }
        }.onFailure { logError("QQ点歌封面下载失败", it) }
            .getOrNull()
            .also { connection?.disconnect() }
    }

    private fun downloadAudio(url: String, part: File, target: File, valid: () -> Boolean): Boolean {
        if (url.isBlank() || !valid()) return false
        var connection: HttpURLConnection? = null
        return runCatching {
            connection = URL(url).openConnection() as HttpURLConnection
            connection?.connectTimeout = AUDIO_CONNECT_TIMEOUT_MS
            connection?.readTimeout = AUDIO_READ_TIMEOUT_MS
            connection?.instanceFollowRedirects = true
            connection?.setRequestProperty("User-Agent", "MicroMessenger Client")
            connection?.setRequestProperty("Referer", "https://y.qq.com/")
            val responseCode = connection?.responseCode ?: return@runCatching false
            if (responseCode !in 200..299) return@runCatching false
            val contentType = connection?.contentType.orEmpty().substringBefore(';').lowercase()
            if (contentType.startsWith("text/") || contentType.contains("json") || contentType.contains("xml")) {
                return@runCatching false
            }
            val contentLength = connection?.contentLengthLong ?: -1L
            if (contentLength > MAX_AUDIO_BYTES) return@runCatching false
            var total = 0L
            var oversized = false
            connection?.inputStream?.use { input ->
                FileOutputStream(part, false).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    while (true) {
                        if (!valid()) return@runCatching false
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_AUDIO_BYTES) {
                            oversized = true
                            break
                        }
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            } ?: return@runCatching false
            if (!valid() || oversized || !part.isFile || part.length() <= 0L) return@runCatching false
            if (target.exists() && !target.delete()) return@runCatching false
            part.renameTo(target) && target.isFile && target.length() > 0L && isAudioFile(target)
        }.onFailure { logError("QQ点歌歌曲音频下载失败", it) }
            .getOrDefault(false)
            .also { connection?.disconnect() }
    }

    private fun isAudioFile(file: File): Boolean {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.let { it > 0L } == true
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun audioSuffix(url: String): String {
        val path = runCatching { URL(url).path.lowercase() }.getOrDefault("")
        return SUPPORTED_AUDIO_SUFFIXES.firstOrNull(path::endsWith) ?: ".audio"
    }

    private fun deleteFile(file: File) {
        if (file.exists() && !file.delete()) file.deleteOnExit()
    }

    private fun isGroup(talker: String): Boolean = talker.endsWith("@chatroom") || talker.endsWith("@im.chatroom")

    companion object {
        private const val MAX_THUMB_BYTES = 128 * 1024
        private const val VOICE_CACHE_DIR = "AeonLab_qq_music_order_voice"
        private const val AUDIO_CONNECT_TIMEOUT_MS = 15_000
        private const val AUDIO_READ_TIMEOUT_MS = 30_000
        private const val MAX_AUDIO_BYTES = 128L * 1024L * 1024L
        private val SUPPORTED_AUDIO_SUFFIXES = listOf(".mp3", ".m4a", ".mp4", ".flac", ".ogg", ".wav")
    }
}
