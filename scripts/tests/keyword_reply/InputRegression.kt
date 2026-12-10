package com.aeonlab.toolkit.hooks.items.autoreply
import android.content.Context
import com.aeonlab.toolkit.preferences.AeonLabStorage
import com.aeonlab.toolkit.hooks.items.musicorder.QQMusicOrderSettings as Settings
import com.aeonlab.toolkit.hooks.items.musicorder.QQMusicOrderCommand as Command
import java.io.File
import java.nio.file.Files
fun main() {
 var checks=0
 fun verify(v:Boolean) { check(v); checks++ }
 val prefs=AeonLabStorage.prefs.values
 val s=Settings(Context())
 fun delivery(text:String)=Command.parse(text,s.cardTriggers(),s.voiceTriggers(),false)?.delivery
 verify(s.cardTriggers()==listOf("点歌"))
 verify(s.voiceTriggers()==listOf("语音点歌"))
 verify(delivery("点歌 晴天")==Command.Delivery.CARD)
 verify(delivery("语音点歌 晴天")==Command.Delivery.VOICE)
 prefs[Settings.KEY_TRIGGERS]="来首"
 verify(delivery("来首 晴天")==Command.Delivery.CARD)
 verify(s.voiceTriggers()==listOf("语音点歌"))
 prefs[Settings.KEY_CARD_TRIGGERS]="卡片，分享,卡片"
 prefs[Settings.KEY_VOICE_TRIGGERS]="演唱，唱歌"
 verify(s.cardTriggers()==listOf("卡片","分享"))
 verify(delivery("卡片 晴天")==Command.Delivery.CARD)
 verify(delivery("唱歌 晴天")==Command.Delivery.VOICE)
 prefs[Settings.KEY_VOICE_TRIGGERS]=" ， "
 verify(s.voiceTriggers()==listOf("语音点歌"))
 verify(Settings(null).voiceTriggers()==listOf("语音点歌"))
 val root=Files.createTempDirectory("input-audio-").toFile()
 var active=true
 var decoded=0
 var synthesized=0
 var seen=""
 val prompt="保留【上下文】与 JSON {\"requested\":true}\n".repeat(50)
 fun synth(text:String,valid:()->Boolean):File {
  synthesized++; seen=text
  return File(File(root,"job").apply {mkdirs()},"voice.mp3").apply {writeBytes(byteArrayOf(1,2,3))}
 }
 fun decode(audio:File,target:File):Int {
  check(audio.isFile); decoded++
  target.writeBytes(ByteArray(24000*2).also { for(i in 0 until 24000) {it[i*2]=0x34;it[i*2+1]=0x12} })
  return 24000
 }
 try {
  val bytes=XiaozhiQuestionAudio.pcm16k(prompt,{active},::synth,::decode)
  verify(seen==prompt && bytes.size==32000)
  verify(bytes[0]==0x34.toByte() && bytes[1]==0x12.toByte())
  verify(root.walkTopDown().none {it.isFile})
  active=false
  verify(XiaozhiQuestionAudio.pcm16k(prompt,{active},::synth,::decode).isEmpty())
  verify(synthesized==1 && decoded==1)
  active=true
  val late=XiaozhiQuestionAudio.pcm16k(prompt,{active},{text,v->synth(text,v).also {active=false}},::decode)
  verify(late.isEmpty() && decoded==1)
  verify(root.walkTopDown().none {it.isFile})
  active=true
  val cancelDecode=XiaozhiQuestionAudio.pcm16k(prompt,{active},::synth,{a,t-> decode(a,t).also {active=false}})
  verify(cancelDecode.isEmpty() && root.walkTopDown().none {it.isFile})
  active=true
  verify(runCatching {XiaozhiQuestionAudio.pcm16k(prompt,{active},::synth,{_,t->t.writeBytes(byteArrayOf(1,2));error("decode failed")})}.isFailure)
  verify(root.walkTopDown().none {it.isFile})
  verify(runCatching {XiaozhiQuestionAudio.pcm16k(prompt,{active},::synth,{_,t->t.writeBytes(byteArrayOf(1,2));0})}.isFailure)
  verify(root.walkTopDown().none {it.isFile})
  verify(XiaozhiQuestionAudio.pcm16k(prompt,{active},{_,_->null},::decode).isEmpty())
  val equal=XiaozhiQuestionAudio.pcm16k(prompt,{active},::synth,{_,t->t.writeBytes(byteArrayOf(0,-128,-1,127));16000})
  verify(equal.contentEquals(byteArrayOf(0,-128,-1,127)))
 } finally {root.deleteRecursively()}
 println("Production trigger settings/question audio: $checks checks passed")
}
