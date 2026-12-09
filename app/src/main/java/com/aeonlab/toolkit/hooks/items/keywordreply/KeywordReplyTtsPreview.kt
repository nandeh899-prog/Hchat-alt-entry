package com.aeonlab.toolkit.hooks.items.keywordreply
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import com.aeonlab.toolkit.hooks.items.textvoice.BiliTextVoiceClient
import com.aeonlab.toolkit.hooks.items.textvoice.TextVoiceSettings
import java.io.File
import java.util.concurrent.Executors
/** 在线音色试听；播放完成后删除临时音频。 */
internal object KeywordReplyTtsPreview {
 private val executor = Executors.newSingleThreadExecutor { Thread(it, "AeonLab-TtsPreview").apply { isDaemon = true } }
 @Volatile private var player: MediaPlayer? = null
 fun preview(context: Context, key: String) {
  val host = context.applicationContext ?: context
  executor.execute {
   val option = TextVoiceSettings.voiceOptions.firstOrNull { it.key == key } ?: TextVoiceSettings.voiceOptions.first()
   val file = File(File(host.cacheDir, "keyword_reply_tts_preview").apply { mkdirs() }, "preview_${System.nanoTime()}.mp3")
   try {
    BiliTextVoiceClient().synthesize("你好，这是音色试听", option.voiceId, 0, file)
    Handler(Looper.getMainLooper()).post {
     try {
      player?.release()
      val media = MediaPlayer(); player = media
      media.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
      media.setDataSource(file.absolutePath)
      media.setOnCompletionListener { it.release(); if (player === it) player = null; file.delete() }
      media.setOnErrorListener { mp, _, _ -> mp.release(); if (player === mp) player = null; file.delete(); true }
      media.setOnPreparedListener { it.start() }; media.prepareAsync()
     } catch (_: Exception) { file.delete() }
    }
   } catch (_: Exception) { file.delete() }
  }
 }
}