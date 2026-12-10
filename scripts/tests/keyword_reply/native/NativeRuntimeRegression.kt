package com.aeonlab.toolkit.hooks.items.keywordreply
import android.content.Context
import com.aeonlab.toolkit.hooks.api.core.WeChatApis as Api
import com.aeonlab.toolkit.hooks.api.model.WeChatMessage
import java.util.Properties
import java.nio.file.Files
import java.net.InetSocketAddress
import com.sun.net.httpserver.HttpServer
fun runRuntimeRegression():Int {
 var checks=0
 fun verify(ok:Boolean) {check(ok){"native runtime ${checks+1}"};checks++}
 val root=Files.createTempDirectory("keyword-host-").toFile();val context=Context(root)
 val config=Properties().apply {
  setProperty("kr_master","true");setProperty("kr_max_enable","true");setProperty("kr_max_daily","2")
  setProperty("kr_rules","[{\"id\":\"1\",\"keyword\":\"hello\",\"replyContent\":\"reply\"}]")
 }
 val snapshot=KeywordReplyLegacyConfig.convert(config)
 verify(runCatching {KeywordReplyNativeRuntime(context,snapshot,{true})}.isFailure)
 snapshot.put("activationReady",true)
 snapshot.getJSONObject("raw").put("kr_bot_enable","true")
 verify(runCatching {KeywordReplyNativeRuntime(context,snapshot,{true})}.isFailure)
 verify(Api.changes.listeners.isEmpty())
 snapshot.put("aiProfiles",org.json.JSONObject().put("p",org.json.JSONObject().put("apiKey","k").put("apiUrl","http://127.0.0.1:1/v1").put("modelName","m")))
 snapshot.put("textAiProfile","p")
 snapshot.getJSONObject("raw").put("rai_vision_enabled","true")
 verify(runCatching {KeywordReplyNativeRuntime(context,snapshot,{true})}.isFailure)
 snapshot.getJSONObject("raw").put("rai_vision_enabled","false")
 snapshot.getJSONObject("raw").put("kr_bot_enable","false")
 var active=true
 val runtime=KeywordReplyNativeRuntime(context,snapshot,{active})
 try {
  Api.changes.ready=false;verify(!runtime.install() && Api.changes.listeners.isEmpty())
  Api.changes.ready=true;verify(runtime.install() && runtime.install() && Api.changes.listeners.size==1)
  val first=WeChatMessage(1);Api.changes.emit(first);verify(runtime.awaitIdle() && Api.sent==1)
  Api.changes.emit(first);Api.changes.emit(WeChatMessage(2),false)
  verify(runtime.awaitIdle() && Api.sent==1)
  val logs=com.aeonlab.toolkit.utils.HLog.messages
  verify(logs.count {it.endsWith("收到新增事件")}==1)
  verify(logs.none {it.contains("text:friend") || it.contains("hello") || it.contains("apiKey")})
  active=false;Api.changes.emit(WeChatMessage(3));verify(runtime.awaitIdle() && Api.sent==1)
  active=true;Api.changes.emit(WeChatMessage(4));verify(runtime.awaitIdle() && Api.sent==2)
  Api.changes.emit(WeChatMessage(5));verify(runtime.awaitIdle() && Api.sent==2)
  Api.self="other";Api.changes.emit(WeChatMessage(6));verify(runtime.awaitIdle() && Api.sent==3)
 } finally {runtime.close()}
 verify(Api.changes.listeners.isEmpty())
 Api.changes.emit(WeChatMessage(7));verify(Api.sent==3)
 // 真实运行端路由：命中、重复投递与冷却均不可进入 AI，未命中才请求一次。
 Api.self="self"
 val routingSnapshot=KeywordReplyLegacyConfig.convert(Properties().apply {
  setProperty("kr_master","true");setProperty("kr_bot_enable","true")
  setProperty("kr_rules","[{\"id\":\"routing\",\"keyword\":\"hello\",\"replyContent\":\"reply\",\"cooldownSeconds\":60}]")
 }).put("activationReady",true).put("aiProfiles",snapshot.getJSONObject("aiProfiles")).put("textAiProfile","p")
 val aiRequests=java.util.concurrent.atomic.AtomicInteger()
 val aiSent=java.util.concurrent.atomic.AtomicInteger()
 val routing=KeywordReplyNativeRuntime(context,routingSnapshot,{true}, { _,_,p ->
  KeywordReplyBotDispatcher(p,{Api.self},{_,_->aiRequests.incrementAndGet();"AI"},
   {_,_,valid->if(valid()){aiSent.incrementAndGet();true}else false},{_,_,_->false},{throw it})
 })
 try {
  verify(routing.install())
  Api.changes.emit(WeChatMessage(101));verify(routing.awaitIdle() && aiRequests.get()==0)
  Api.changes.emit(WeChatMessage(101));verify(routing.awaitIdle() && aiRequests.get()==0)
  Api.changes.emit(WeChatMessage(102));verify(routing.awaitIdle() && aiRequests.get()==0)
  Api.changes.emit(WeChatMessage(103,content="#ordinary"));verify(routing.awaitIdle() && aiRequests.get()==1 && aiSent.get()==1)
  Api.changes.emit(WeChatMessage(103,content="#ordinary"));verify(routing.awaitIdle() && aiRequests.get()==1)
 } finally { routing.close() }
 // 图片跨会话隔离、图片解析器接线及关闭后不再识别。
 val visionSnapshot=org.json.JSONObject(routingSnapshot.toString())
 visionSnapshot.getJSONObject("raw").put("rai_vision_enabled","true").put("rai_vision_api_key","test").put("rai_vision_keyword","这是什么,看看")
 val visionCalls=java.util.concurrent.atomic.AtomicInteger()
 val resolved=java.util.concurrent.atomic.AtomicInteger()
 val visionTexts=java.util.concurrent.CopyOnWriteArrayList<String>()
 val visionRuntime=KeywordReplyNativeRuntime(context,visionSnapshot,{true}, { _,_,p ->
  KeywordReplyBotDispatcher(p,{Api.self},{request,_->visionTexts.add(request.input.content);"AI"},
   {_,_,valid->valid()},{_,_,_->false},{throw it})
 }, {path,valid-> if(valid()){verify(path=="/resolved/image.jpg");visionCalls.incrementAndGet();"一只猫"}else null},
 {if(resolved.incrementAndGet()==1) "" else "/resolved/image.jpg"})
 try {
  verify(visionRuntime.install())
  Api.changes.emit(WeChatMessage(201,content="",text=false,image=true,imagePath="db-token"))
  verify(visionRuntime.awaitIdle() && resolved.get()==1 && visionCalls.get()==0)
  Api.changes.emit(WeChatMessage(202,talker="other",content="#这是什么"))
  verify(visionRuntime.awaitIdle() && visionCalls.get()==0)
  Api.changes.emit(WeChatMessage(205,content="#今天天气"))
  verify(visionRuntime.awaitIdle() && visionCalls.get()==0 && resolved.get()==1)
  Api.changes.emit(WeChatMessage(203,content="#这是什么"))
  verify(visionRuntime.awaitIdle() && resolved.get()==2 && visionCalls.get()==1)
  verify(visionTexts.any {it.contains("一只猫") && it.contains("这是什么")})
  Api.changes.emit(WeChatMessage(206,content="#这是什么"))
  verify(visionRuntime.awaitIdle() && visionCalls.get()==1)
 } finally {visionRuntime.close()}
 Api.changes.emit(WeChatMessage(204,content="#看看"))
 verify(visionCalls.get()==1)
 val input=KeywordReplyPolicy.Input("self","friend","friend","hello",false,false,false,false,true,"",720,0)
 val sender=KeywordReplySender(context,input,Properties())
 val server=HttpServer.create(InetSocketAddress("127.0.0.1",0),0)
 server.createContext("/text") {e->val bytes="网络回复".toByteArray();e.sendResponseHeaders(200,bytes.size.toLong());e.responseBody.use{it.write(bytes)}}
 server.start()
 try {
  verify(sender.send("netText","http://127.0.0.1:${server.address.port}/text"){true})
  verify(Api.contents.last()=="text:friend:网络回复")
  verify(!sender.send("netText","http://127.0.0.1:${server.address.port}/text"){false})
  verify(!sender.send("image1","/nonexistent"){true})
  verify(root.walkTopDown().none {it.isFile})
 } finally {server.stop(0);root.deleteRecursively()}
 return checks
}
