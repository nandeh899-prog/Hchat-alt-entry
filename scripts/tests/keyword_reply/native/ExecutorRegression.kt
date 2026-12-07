package com.aeonlab.toolkit.hooks.items.keywordreply
import org.json.JSONArray
import org.json.JSONObject
import java.util.Properties
fun runExecutorRegression():Int {
 var checks=0
 fun verify(ok:Boolean) { check(ok) { "executor ${checks+1}" };checks++ }
 val input=KeywordReplyPolicy.Input("self","group@chatroom","sender","hello",true,false,false,false,true,"",720,0)
 val config=Properties().apply {setProperty("kr_auto_at","true");setProperty("kr_sign_enable","true");setProperty("kr_sign","签名")}
 val rule=JSONObject().put("steps",JSONArray().put(JSONObject().put("legacyType","text").put("content","回复"))
  .put(JSONObject().put("legacyType","image1").put("content","/image")))
 val calls=mutableListOf<String>();val waits=mutableListOf<Long>()
 var active=true;var errors=0
 val executor=KeywordReplyRuleExecutor({type,value,valid->check(valid());calls+="$type:$value";true},{errors++},{delay,valid->waits+=delay;valid()},{it.last})
 verify(executor.execute(rule,config,input){active})
 verify(calls==listOf("text:[AtWx=sender] 回复\n签名","image1:/image"))
 verify(waits==listOf(300L))
 calls.clear();waits.clear()
 rule.getJSONArray("steps").getJSONObject(1).put("enabled",false)
 config.setProperty("kr_delay_enable","true");config.setProperty("kr_delay_range","10-20")
 verify(executor.execute(rule,config,input){true} && waits==listOf(20L) && calls.size==1)
 rule.getJSONArray("steps").getJSONObject(1).put("enabled",true);config.remove("kr_delay_enable")
 calls.clear()
 val cancel=KeywordReplyRuleExecutor({type,_,_->calls+=type;active=false;true},{errors++},{_,valid->valid()})
 verify(cancel.execute(rule,config,input){active} && calls==listOf("text"))
 active=true;calls.clear()
 val interrupt=KeywordReplyRuleExecutor({type,_,_->calls+=type;true},{errors++},{_,_->throw InterruptedException()})
 verify(interrupt.execute(rule,config,input){active} && calls==listOf("text"))
 verify(Thread.interrupted())
 val failed=KeywordReplyRuleExecutor({_,_,_->error("injected")},{errors++},{_,valid->valid()})
 verify(!failed.execute(rule,config,input){true} && errors==2)
 verify(!executor.execute(rule,config,input){false})
 verify(KeywordReplyRuleExecutor.formatText("x",config,input.copy(group=false))=="x\n签名")
 verify(runCatching {KeywordReplyRuleExecutor.formatText("x",config,input.copy(sender="bad]id"))}.isFailure)
 return checks
}