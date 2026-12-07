package com.aeonlab.toolkit.hooks.api.message
import com.aeonlab.toolkit.hooks.api.model.WeChatMessage
class WeChatMessageChangeApi {
 data class MessageChange(val message:WeChatMessage?,val isInsert:Boolean=true)
 inner class Subscription(val callback:(MessageChange)->Unit) {fun unsubscribe() {listeners.remove(this)}}
 val listeners=mutableListOf<Subscription>();var isInstalled=false;var ready=true
 fun install(){isInstalled=ready}
 fun subscribe(callback:(MessageChange)->Unit):Subscription=Subscription(callback).also {listeners+=it}
 fun emit(message:WeChatMessage,insert:Boolean=true){listeners.toList().forEach {it.callback(MessageChange(message,insert))}}
}
