package com.aeonlab.toolkit.hooks.items.musicorder
import android.content.Context
class QQMusicOrderSettings(context: Context) {
 fun isEnabled() = enabled
 fun sendAsCard() = true
 fun sendAsVoice() = false
 fun interceptOwnCommand() = true
 fun triggers() = listOf("点歌")
 fun cardTriggers() = listOf("点歌")
 fun voiceTriggers() = listOf("语音点歌")
 fun allowedTalkers() = allowed
 fun saveAllowedTalkers(values: Set<String>) {}
 companion object { @Volatile var enabled = true; var allowed = emptySet<String>(); var customSinger = false }
 fun replaceCoverWithAvatar() = false
 fun appId() = "app"
 fun customSingerEnabled() = customSinger
 fun defaultSinger() = ""
 fun replaceSingerWithNickname() = false
}
class QQMusicClient {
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
