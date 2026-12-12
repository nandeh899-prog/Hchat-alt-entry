package com.aeonlab.toolkit.hooks.items.musicorder
import android.content.Context
import com.aeonlab.toolkit.hooks.api.core.WeChatApis as Api
import com.aeonlab.toolkit.hooks.items.script.ScriptSendButtonHook as Button
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
fun runMusicRuntimeRegression(context: Context, track: QQMusicTrack): Int {
 QQMusicOrderSettings.sharedConfig.setProperty("music_default_source", "qq")
 var checks = 0
 fun verify(v: Boolean) { check(v); checks++ }
 val entered = CountDownLatch(1); val release = CountDownLatch(1); val barrier = CountDownLatch(1)
 val runtime = QQMusicOrderRuntime(context) {_, failure -> if (failure != null) throw AssertionError(failure) }
 try {
  Api.account = "old"; QQMusicOrderSettings.enabled = true
  Api.cardResult = true; Api.duringCard = {}
  val before = Api.cards
  val searched = java.util.Collections.synchronizedList(mutableListOf<String>())
  QQMusicClient.handler = { word ->
   searched.add(word)
   if (word == "slow") { entered.countDown(); check(release.await(10, TimeUnit.SECONDS)) }
   if (word == "barrier") { barrier.countDown(); QQMusicSearchResult.NotFound }
   else QQMusicSearchResult.Success(track)
  }
  runtime.install {}
  verify(!Button.handler("普通文字"))
  verify(Button.handler("点歌slow"))
  verify(entered.await(10, TimeUnit.SECONDS))
  verify(Button.handler("点歌queued-old"))
  Api.account = "new"
  verify(Button.handler("点歌barrier"))
  release.countDown()
  verify(barrier.await(10, TimeUnit.SECONDS))
  verify(Api.cards == before)
  verify("queued-old" !in searched)
  Api.account = ""
  val calls = QQMusicClient.calls
  verify(Button.handler("点歌unknown"))
  verify(QQMusicClient.calls == calls)
 } finally { release.countDown(); runtime.destroy() }
 val dead = QQMusicOrderRuntime(context) {_, _ -> }
 val blocked = CountDownLatch(1); val unblock = CountDownLatch(1); val finished = CountDownLatch(1)
 Api.account = "self"; val before = Api.cards
 QQMusicClient.handler = {
  blocked.countDown()
  try { unblock.await(10, TimeUnit.SECONDS) } catch (_: InterruptedException) { /* 模拟不可中断库返回 */ }
  QQMusicSearchResult.Success(track).also { finished.countDown() }
 }
 try {
  dead.install {}; verify(Button.handler("点歌destroy")); verify(blocked.await(10, TimeUnit.SECONDS))
  dead.destroy(); unblock.countDown(); verify(finished.await(10, TimeUnit.SECONDS))
  val field = dead.javaClass.getDeclaredField("executor").apply { isAccessible = true }
  verify((field.get(dead) as java.util.concurrent.ExecutorService).awaitTermination(10, TimeUnit.SECONDS))
  // 发送有效性回调由服务在搜索之后复查；销毁后即使底层返回也不提交发送。
  verify(Api.cards == before)
 } finally { unblock.countDown(); dead.destroy() }
 val delivery = QQMusicOrderRuntime(context) { _, error -> if (error != null) throw AssertionError(error) }
 try {
  Api.account = "self"; Api.cardResult = true; Api.voiceResult = true
  QQMusicClient.handler = { QQMusicSearchResult.Success(track) }
  delivery.install {}
  val cards = Api.cards; val voices = Api.voices
  val executorField = delivery.javaClass.getDeclaredField("executor").apply { isAccessible = true }
  val queue = executorField.get(delivery) as java.util.concurrent.ExecutorService
  verify(Button.handler("点歌测试卡片"))
  queue.submit {}.get(10, TimeUnit.SECONDS)
  verify(Api.cards == cards + 1 && Api.voices == voices)
  verify(Button.handler("语音点歌测试语音"))
  queue.submit {}.get(10, TimeUnit.SECONDS)
  verify(Api.cards == cards + 1 && Api.voices == voices + 1)
 } finally { delivery.destroy() }
 return checks
}
