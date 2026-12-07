package com.aeonlab.toolkit.hooks.items.musicorder
import android.content.Context
class QQMusicOrderSettings(context: Context) {
 fun isEnabled() = enabled
 fun sendAsCard() = true
 fun sendAsVoice() = false
 fun interceptOwnCommand() = true
 fun triggers() = listOf("点歌")
 fun allowedTalkers() = emptySet<String>()
 fun saveAllowedTalkers(values: Set<String>) {}
 companion object { @Volatile var enabled = true }
 fun replaceCoverWithAvatar() = false
 fun appId() = "app"
 fun customSingerEnabled() = false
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
