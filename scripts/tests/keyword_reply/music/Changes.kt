package com.aeonlab.toolkit.hooks.api.message
class WeChatMessageChangeApi {
 class MessageChange(val isInsert: Boolean, val message: Message?)
 class Message {
  fun isText() = true; fun isSystem() = false; fun isOutgoing() = false; fun isGroupChat() = false
  val createTime = System.currentTimeMillis(); val talker = "friend"; val content = "点歌歌"; val msgId = 1L
  fun getSendTalker() = "friend"
 }
 fun install() {}
 fun subscribe(handler: (MessageChange) -> Unit): Any? = Any()
}
