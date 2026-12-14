package com.aeonlab.toolkit.hooks.items.musicorder

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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

    internal fun configuredPlatform(): Platform = when (MusicSourcePolicy.preferred(settings.musicConfig())) {
        "qq" -> Platform.QQ
        "netease" -> Platform.NETEASE
        "kuwo" -> Platform.KUWO
        "soda" -> Platform.QISHUI
        "migu" -> Platform.MIGU
        else -> Platform.KUGOU
    }
    fun send(talker: String, sender: String, keyword: String, platform: Platform? = null,
             card: Boolean = true, voice: Boolean = false, customSinger: String? = null, config: Properties = Properties(),
             allowFallback: Boolean = true, valid: () -> Boolean = { true }, sourceOverride: String? = null): Result {
        if (talker.isBlank() || keyword.isBlank() || !valid()) return Result(error = "目标或请求已失效")
        if (!card && !voice) return Result(error = "请至少开启音乐卡片或歌曲语音发送")
        val snapshot = settings.musicConfig(config)
        val preferred = sourceOverride ?: if (platform == Platform.QISHUI) "soda" else platform?.name?.lowercase(Locale.ROOT).orEmpty()
        val candidates = MusicSourcePolicy.candidates(snapshot, preferred, allowFallback)
        if (candidates.isEmpty()) return Result(error = "没有已启用的音源平台")
        var result = Result(error = "未搜到可用歌曲")
        for (source in candidates) {
            if (!valid() || Thread.currentThread().isInterrupted) return Result(error = "请求已取消")
            HLog.i("[AeonLab:Music] 尝试音源 source=$source keyword=$keyword")
            result = sendOne(talker, sender, keyword, source, card, voice, customSinger, snapshot, valid)
            // 卡片调用失败不跨源重发，避免微信已接收但返回失败导致重复交付。
            if (result.sent || result.error.contains("卡片发送失败")) return result
            HLog.i("[AeonLab:Music] 音源未完成 source=$source reason=${result.error}")
        }
        return result
    }
    private fun sendOne(talker: String, sender: String, keyword: String, source: String,
             card: Boolean, voice: Boolean, customSinger: String?, config: Properties,
             valid: () -> Boolean): Result {
        if (talker.isBlank() || keyword.isBlank() || !valid()) return Result(error = "目标或请求已失效")
        if (!card && !voice) return Result(error = "请至少开启音乐卡片或歌曲语音发送")
        return runCatching {
            val snapshot = config
            val custom = snapshot.getProperty("api_url_$source", "").isNotBlank()
            val configuredTrack = if (custom) providers.search(source, keyword, snapshot, valid) else null
            if (!valid()) return Result(error = "请求已取消")
            // 旧配置的自定义接口不可用时，仍尝试本平台内置源；不能跳过当前平台或伪装成功。
            val builtinConfig = Properties().apply { putAll(snapshot); remove("api_url_$source") }
            HLog.i("[AeonLab:Music] 搜索完成 configured=${configuredTrack != null}")
            val track = configuredTrack ?: if (source != "qq") {
                providers.search(source, keyword, builtinConfig, valid) ?: return Result(error = "未搜到可用歌曲")
            } else when (val result = client.search(keyword)) {
                is QQMusicSearchResult.Success -> result.track
                QQMusicSearchResult.NotFound -> return Result(error = "未搜到")
                QQMusicSearchResult.Unavailable -> return Result(error = "获取失败，可能是版权限制或数字专辑")
            }
            HLog.i("[AeonLab:Music] 曲目信息已就绪 source=$source")
            if (!valid()) return Result(error = "请求已取消")
            val sentCard = if (card) {
                val singer = resolveSinger(talker, sender, customSinger, track.singer)
                val avatarUrl = if (settings.replaceCoverWithAvatar()) {
                    WeChatApis.contact().contacts()?.getAvatarUrl(sender, true).orEmpty()
                } else ""
                val albumUrl = avatarUrl.ifBlank { track.coverUrl }
                val appId = settings.appId()
                val xmlCard = configuredTrack != null && source in MusicSourcePolicy.customSources(snapshot)
                val originalAvatar = xmlCard && avatarUrl.isNotBlank()
                val imageUrl = if (originalAvatar) avatarUrl else albumUrl.replace("R500x500", "R300x300")
                val thumbData = downloadThumb(imageUrl, valid, originalAvatar)
                val result = if (xmlCard) {
                    val xml = musicCardXml(track, singer, albumUrl, appId)
                    HLog.i("[AeonLab:Music] 卡片出站 type=76 appId=$appId cover=${albumUrl.isNotBlank()} thumbBytes=${thumbData?.size ?: 0}")
                    valid() && WeChatApis.message().sender()?.sendXml(talker, xml, thumbData) == true
                } else {
                    HLog.i("[AeonLab:Music] 卡片出站 type=media appId=$appId thumbBytes=${thumbData?.size ?: 0}")
                    valid() && WeChatApis.interaction().media()?.shareMusicWithMetadata(
                        talker, track.title, singer, track.landingUrl, track.playUrl,
                        track.lyric.ifBlank { "[99:99.99]暂无歌词" }, albumUrl, thumbData, appId) == true
                }
                HLog.i("[AeonLab:Music] 微信卡片提交 accepted=$result（不代表远端已收取） landingHost=${runCatching { URL(track.landingUrl).host }.getOrDefault("")} audioHost=${runCatching { URL(track.playUrl).host }.getOrDefault("")}")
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

    internal fun musicCardXml(track: QQMusicTrack, singer: String, cover: String, appId: String): String {
        fun xml(value: String) = value.filter { it >= ' ' && it != '\uFFFE' && it != '\uFFFF' || it in "\t\r\n" }
            .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;")
        val image = xml(cover)
        val artist = xml(singer)
        return buildString {
            append("<msg><appmsg appid=\"${xml(appId)}\" sdkver=\"0\">")
            append("<title>${xml(track.title)}</title><des>$artist</des><action>view</action><type>76</type>")
            append("<url>${xml(track.landingUrl.ifBlank { track.playUrl })}</url><dataurl>${xml(track.playUrl)}</dataurl>")
            append("<thumburl>$image</thumburl><songalbumurl>$image</songalbumurl>")
            append("<songlyric>${xml(track.lyric.ifBlank { "[99:99.99]暂无歌词" })}</songlyric>")
            append("<musicShareItem><mvCoverUrl>$image</mvCoverUrl><mvSingerName>$artist</mvSingerName>")
            append("<mid>getlinkmid_</mid></musicShareItem></appmsg></msg>")
        }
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

    private fun downloadThumb(url: String, valid: () -> Boolean, originalAvatar: Boolean): ByteArray? {
        if (url.isBlank() || !valid()) return null
        var connection: HttpURLConnection? = null
        return try {
            connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("User-Agent", "MicroMessenger Client")
            val status = connection.responseCode
            if (status !in 200..299) {
                logError("封面下载失败 status=$status host=${URL(url).host}", null)
                return null
            }
            val bytes = connection.inputStream.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    if (!valid() || Thread.currentThread().isInterrupted) return null
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (output.size() + read > MAX_COVER_DOWNLOAD_BYTES) {
                        logError("封面原图超过下载上限", null)
                        return null
                    }
                    output.write(buffer, 0, read)
                }
                output.toByteArray()
            }
            if (!valid()) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                logError("封面内容不是有效图片 bytes=${bytes.size} type=${connection.contentType}", null)
                return null
            }
            // 仅自定义源的头像按 AppMsg 的上限传原始字节，普通封面和媒体卡片保持原限制。
            if (originalAvatar && bytes.size <= MAX_XML_AVATAR_BYTES &&
                maxOf(bounds.outWidth, bounds.outHeight) <= 2048) {
                HLog.i("[AeonLab:Music] 原图头像 bytes=${bytes.size} width=${bounds.outWidth} height=${bounds.outHeight}")
                return bytes
            }
            val options = BitmapFactory.Options().apply { inSampleSize = 1 }
            while (maxOf(bounds.outWidth, bounds.outHeight) / options.inSampleSize > 512)
                options.inSampleSize *= 2
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
            var bitmap = decoded
            try {
                val scale = minOf(1.0, 256.0 / maxOf(decoded.width, decoded.height))
                if (scale < 1.0) bitmap = Bitmap.createScaledBitmap(decoded,
                    maxOf(1, (decoded.width * scale).toInt()), maxOf(1, (decoded.height * scale).toInt()), true)
                // 透明封面必须保留 alpha，转 JPEG 会把透明区域压成黑底。
                val alpha = decoded.hasAlpha()
                val format = if (alpha) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                // PNG 忽略 quality，超限时按比例缩小并保留透明像素。
                for ((attempt, quality) in listOf(85, 65, 45, 25).withIndex()) {
                    if (!valid()) return null
                    if (alpha && attempt > 0) {
                        val previous = bitmap
                        bitmap = Bitmap.createScaledBitmap(previous, maxOf(1, previous.width * 2 / 3),
                            maxOf(1, previous.height * 2 / 3), true)
                        if (previous !== decoded && previous !== bitmap) previous.recycle()
                    }
                    val output = ByteArrayOutputStream()
                    if (bitmap.compress(format, quality, output)) {
                        val thumb = output.toByteArray()
                        if (thumb.isNotEmpty() && thumb.size <= MAX_THUMB_BYTES) {
                            HLog.i("[AeonLab:Music] 封面缩略图 original=${bytes.size} thumb=${thumb.size} width=${bitmap.width} height=${bitmap.height} alpha=$alpha format=$format")
                            return thumb
                        }
                    }
                }
                logError("封面压缩后仍超过缩略图上限", null)
                null
            } finally {
                if (bitmap !== decoded) bitmap.recycle()
                decoded.recycle()
            }
        } catch (error: Exception) {
            logError("封面处理失败", error)
            null
        } finally { connection?.disconnect() }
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
        private const val MAX_XML_AVATAR_BYTES = 512 * 1024
        private const val MAX_THUMB_BYTES = 32 * 1024
        private const val MAX_COVER_DOWNLOAD_BYTES = 8 * 1024 * 1024
        private const val VOICE_CACHE_DIR = "AeonLab_qq_music_order_voice"
        private const val AUDIO_CONNECT_TIMEOUT_MS = 15_000
        private const val AUDIO_READ_TIMEOUT_MS = 30_000
        private const val MAX_AUDIO_BYTES = 128L * 1024L * 1024L
        private val SUPPORTED_AUDIO_SUFFIXES = listOf(".mp3", ".m4a", ".mp4", ".flac", ".ogg", ".wav")
    }
}
