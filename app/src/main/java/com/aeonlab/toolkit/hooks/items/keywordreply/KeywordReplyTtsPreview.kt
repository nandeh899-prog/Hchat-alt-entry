package com.aeonlab.toolkit.hooks.items.keywordreply
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import com.aeonlab.toolkit.utils.HLog
import java.io.File
import java.util.Properties
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
/** 只播放最后一次试听；取消覆盖排队、合成中、待交付和已播放资源。 */
internal object KeywordReplyTtsPreview {
    private val executor = ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, LinkedBlockingQueue<Runnable>(),
        java.util.concurrent.ThreadFactory { Thread(it, "AeonLab-TtsPreview").apply { isDaemon = true } })
    private val main = Handler(Looper.getMainLooper())
    private val generation = AtomicLong()
    // Player and playingFile are only touched by main-thread callbacks.
    private var player: MediaPlayer? = null
    private var playingFile: File? = null
    private fun cleanup(file: File) { file.delete(); file.parentFile?.delete() }
    private fun releaseCurrent() {
        val old = player; player = null
        runCatching { old?.release() }.onFailure { HLog.e("[AeonLab:KeywordReply] 释放试听播放器失败", it) }
        playingFile?.let(::cleanup); playingFile = null
    }
    fun stop() {
        val current = generation.incrementAndGet()
        executor.queue.clear()
        main.post { if (generation.get() == current) releaseCurrent() }
    }
    fun preview(context: Context, key: String) = preview(context, Properties().apply {
        setProperty("rai_tts_voice_reply", "true"); setProperty("rai_tts_module_online", "true")
        setProperty("rai_tts_online_voice", key)
    })
    fun preview(context: Context, config: Properties) {
        val host = context.applicationContext ?: context
        val snapshot = Properties().apply { putAll(config) }
        val current = generation.incrementAndGet()
        val valid = { generation.get() == current }
        executor.queue.clear()
        main.post { if (valid()) releaseCurrent() }
        executor.execute {
            if (!valid()) return@execute
            var file: File? = null
            try {
                val plan = KeywordReplyTtsPolicy.plan(snapshot)
                if (plan == null) { notify(host, "请先填写密钥并开启语音回复", valid); return@execute }
                val tts = KeywordReplyTts(host, plan)
                val audio = tts.synthesize("你好，这是音色试听", valid)
                file = audio
                if (audio == null) { notify(host, tts.failureMessage.ifBlank { "试听合成失败，请检查密钥、音色和网络" }, valid); return@execute }
                if (!valid()) { cleanup(audio); return@execute }
                val accepted = main.post {
                    if (!valid()) { cleanup(audio); return@post }
                    try {
                        releaseCurrent()
                        val media = MediaPlayer(); player = media; playingFile = audio
                        media.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                        media.setDataSource(audio.absolutePath)
                        media.setOnCompletionListener { if (player === it) releaseCurrent() }
                        media.setOnErrorListener { mp, _, _ ->
                            if (player === mp) releaseCurrent()
                            notify(host, "音色试听播放失败", valid); true
                        }
                        media.setOnPreparedListener {
                            try { if (valid() && player === it) it.start() else if (player === it) releaseCurrent() }
                            catch (error: Exception) {
                                if (player === it) releaseCurrent()
                                HLog.e("[AeonLab:KeywordReply] 启动试听失败", error)
                            }
                        }
                        media.prepareAsync()
                    } catch (error: Exception) {
                        releaseCurrent(); cleanup(audio)
                        HLog.e("[AeonLab:KeywordReply] 音色试听失败", error)
                        notify(host, "音色试听播放失败", valid)
                    }
                }
                if (!accepted) cleanup(audio)
                file = null // The posted callback now owns the file, including cancellation cleanup.
            } catch (error: Exception) {
                file?.let(::cleanup)
                HLog.e("[AeonLab:KeywordReply] 音色试听失败", error)
                notify(host, "音色试听失败，请检查配置与网络", valid)
            }
        }
    }
    private fun notify(context: Context, text: String, valid: () -> Boolean) {
        main.post { if (valid()) android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_LONG).show() }
    }
}
