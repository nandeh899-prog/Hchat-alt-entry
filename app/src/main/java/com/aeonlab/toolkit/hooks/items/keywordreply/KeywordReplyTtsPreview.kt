package com.aeonlab.toolkit.hooks.items.keywordreply
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import java.io.File
import java.util.concurrent.Executors
/** 在线音色试听；播放完成后删除临时音频。 */
internal object KeywordReplyTtsPreview {
 private val executor = Executors.newSingleThreadExecutor { Thread(it, "AeonLab-TtsPreview").apply { isDaemon = true } }
 @Volatile private var player: MediaPlayer? = null
 private var playingFile: File? = null
 private fun cleanup(file: File) { file.delete(); file.parentFile?.delete() }
 private fun releaseCurrent() {
  player?.release(); player = null
  playingFile?.let(::cleanup); playingFile = null
 }
 fun preview(context: Context, key: String) = preview(context, java.util.Properties().apply {
  setProperty("rai_tts_voice_reply", "true"); setProperty("rai_tts_module_online", "true")
  setProperty("rai_tts_online_voice", key)
 })
 fun preview(context: Context, config: java.util.Properties) {
  val host = context.applicationContext ?: context
  executor.execute {
   val plan = KeywordReplyTtsPolicy.plan(config)
   if (plan == null) { notify(host, "请先填写当前引擎的密钥并开启语音回复"); return@execute }
   val file = KeywordReplyTts(host, plan).synthesize("你好，这是音色试听") { true }
   if (file == null) { notify(host, "试听合成失败，请检查密钥、音色和网络"); return@execute }
   try {
    Handler(Looper.getMainLooper()).post {
     try {
      releaseCurrent()
      val media = MediaPlayer(); player = media; playingFile = file
      media.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
      media.setDataSource(file.absolutePath)
      media.setOnCompletionListener { if (player === it) releaseCurrent() else { it.release(); cleanup(file) } }
      media.setOnErrorListener { mp, _, _ -> if (player === mp) releaseCurrent() else { mp.release(); cleanup(file) }; notify(host, "音色试听播放失败"); true }
      media.setOnPreparedListener { it.start() }; media.prepareAsync()
     } catch (error: Exception) { cleanup(file); com.aeonlab.toolkit.utils.HLog.e("[AeonLab:KeywordReply] 音色试听失败", error); notify(host, "音色试听播放失败") }
    }
   } catch (error: Exception) { cleanup(file); com.aeonlab.toolkit.utils.HLog.e("[AeonLab:KeywordReply] 音色试听失败", error); notify(host, "音色试听播放失败") }
  }
 }
 private fun notify(context: Context, text: String) {
  Handler(Looper.getMainLooper()).post { android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_LONG).show() }
 }
}