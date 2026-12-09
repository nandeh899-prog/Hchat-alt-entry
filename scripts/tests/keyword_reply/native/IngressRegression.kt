package com.aeonlab.toolkit.hooks.items.keywordreply
import org.json.JSONArray
import org.json.JSONObject
import java.util.Properties
import java.util.concurrent.atomic.AtomicInteger
fun runIngressRegression(): Int {
 var checks=0
 fun verify(ok:Boolean) { check(ok) { "ingress ${checks+1}" }; checks++ }
 var now=1800000000000L; var account="self"; var active=true; var foreground=false
 val input=KeywordReplyPolicy.Input("self","friend","friend","hello",false,false,false,false,true,"",720,0)
 val config=Properties().apply { setProperty("kr_master","true"); setProperty("kr_bg_only","true") }
 val rules=JSONArray().put(JSONObject().put("id","one").put("keyword","hello"))
 val sent=AtomicInteger()
 val engine=KeywordReplyRuleEngine({now},{0},{},{throw it})
 val ingress=KeywordReplyIngress(engine,{now},{account},{active})
 fun event(id:Long)=KeywordReplyIngress.Event(true,true,true,false,id,0,now,input)
 fun receive(e:KeywordReplyIngress.Event)=ingress.receive(e,config,rules,{"day"},emptyList(),
  { e.input.copy(foreground=foreground) },{_,valid -> if(valid()) {sent.incrementAndGet();true} else false})
 try {
  verify(receive(event(1))==KeywordReplyIngress.Result.SUBMITTED && engine.barrier())
  verify(sent.get()==1)
  verify(receive(event(1))==KeywordReplyIngress.Result.DUPLICATE)
  verify(receive(event(2).copy(serverId=50))==KeywordReplyIngress.Result.SUBMITTED && engine.barrier())
  verify(receive(event(3).copy(serverId=50))==KeywordReplyIngress.Result.DUPLICATE)
  verify(receive(event(3))==KeywordReplyIngress.Result.DUPLICATE)
  listOf(event(4).copy(insert=false),event(4).copy(incoming=false),event(4).copy(text=false),event(4).copy(system=true),event(0),event(4).copy(createTime=now-1),event(4).copy(createTime=now+5001)).forEach {
   verify(receive(it)==KeywordReplyIngress.Result.IGNORED)
  }
  active=false; verify(receive(event(4))==KeywordReplyIngress.Result.IGNORED)
  active=true; account="other"; verify(receive(event(4))==KeywordReplyIngress.Result.IGNORED)
  account="self";foreground=true
  // 前台且仅后台响应属于策略拒绝：不回复，也不转交 AI 兜底。
  verify(receive(event(4))==KeywordReplyIngress.Result.IGNORED)
  foreground=false
  verify(receive(event(8))==KeywordReplyIngress.Result.SUBMITTED && engine.barrier() && sent.get()==3)
  verify(receive(event(8))==KeywordReplyIngress.Result.DUPLICATE)
  now+=40000
  verify(receive(event(5).copy(createTime=now-31000))==KeywordReplyIngress.Result.IGNORED)
  verify(receive(event(6))==KeywordReplyIngress.Result.SUBMITTED && engine.barrier() && sent.get()==4)
  var oldValid:(()->Boolean)?=null
  ingress.receive(event(7),config,rules,{"day"},emptyList(),{input},{_,valid->oldValid=valid;false})
  verify(engine.barrier() && oldValid!!.invoke())
  ingress.invalidate();verify(!oldValid!!.invoke())
  // 规则命中但发送失败：必须触发一次 AI 兜底，不能静默。
  var fallback=0
  verify(ingress.receive(event(9),config,rules,{"day"},emptyList(),{input},{_,valid->valid() && false},{fallback++})==KeywordReplyIngress.Result.SUBMITTED)
  verify(engine.barrier() && fallback==1)
  // 冷却期属于规则命中：不重复回复，也不转交 AI。
  val coolRules=JSONArray().put(JSONObject().put("id","cool").put("keyword","hello").put("cooldownSeconds",60))
  var coolFallback=0
  verify(ingress.receive(event(10),config,coolRules,{"day"},emptyList(),{input},{_,valid->valid()},{coolFallback++})==KeywordReplyIngress.Result.SUBMITTED && engine.barrier())
  verify(ingress.receive(event(11),config,coolRules,{"day"},emptyList(),{input},{_,valid->valid()},{coolFallback++})==KeywordReplyIngress.Result.SUBMITTED && engine.barrier())
  verify(coolFallback==0)
 } finally {engine.close()}
 return checks
}
