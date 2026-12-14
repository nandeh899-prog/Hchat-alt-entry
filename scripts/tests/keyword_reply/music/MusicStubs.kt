package com.aeonlab.toolkit.hooks.items.musicorder
import android.content.Context
class QQMusicOrderSettings(context: Context) {
 fun musicConfig(legacy: java.util.Properties = java.util.Properties()) = java.util.Properties().apply { putAll(legacy); putAll(sharedConfig) }
 fun isEnabled() = enabled
 fun sendAsCard() = false
 fun sendAsVoice() = true
 fun interceptOwnCommand() = true
 fun triggers() = listOf("点歌")
 fun cardTriggers() = listOf("点歌")
 fun voiceTriggers() = listOf("语音点歌")
 fun allowedTalkers() = allowed
 fun saveAllowedTalkers(values: Set<String>) {}
 companion object { val sharedConfig = java.util.Properties(); @Volatile var enabled = true; var allowed = emptySet<String>(); var customSinger = false }
 fun replaceCoverWithAvatar() = sharedConfig.getProperty("avatar_test") == "true"
 fun qqUin() = MusicSourcePolicy.uin(sharedConfig.getProperty("music_qq_uin", ""))
 fun nicknameSuffix() = sharedConfig.getProperty("music_nickname_suffix", "")
 fun appId() = "app"
 fun customSingerEnabled() = customSinger
 fun defaultSinger() = ""
 fun replaceSingerWithNickname() = sharedConfig.getProperty("nickname_test", "false") == "true"
}
class QQMusicClient(private val uin: () -> String = { "3449496653" }) {
 fun search(keyword: String): QQMusicSearchResult { calls++; return handler(keyword) }
 companion object {
  var calls = 0
  var handler: (String) -> QQMusicSearchResult = { QQMusicSearchResult.NotFound }
 }
}
data class QQMusicTrack(val title: String, val singer: String, val mid: String, val playUrl: String,
 val lyric: String, val coverUrl: String, val landingUrl: String)
sealed interface QQMusicSearchResult {
 data class Success(val track: QQMusicTrack): QQMusicSearchResult
 data object NotFound: QQMusicSearchResult
 data object Unavailable: QQMusicSearchResult
}

object QQMusicOrderFeature { const val ID = "qq_music_order" }
