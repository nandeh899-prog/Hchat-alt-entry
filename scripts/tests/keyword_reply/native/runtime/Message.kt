package com.aeonlab.toolkit.hooks.api.model
class WeChatMessage(val msgId:Long,val talker:String="friend",val content:String="hello",val createTime:Long=System.currentTimeMillis()+10,
 val incoming:Boolean=true,val text:Boolean=true,val system:Boolean=false,val msgSvrId:Long=0,
 val image:Boolean=false,val imagePath:String="") {
 fun isIncoming()=incoming;fun isText()=text;fun isSystem()=system;fun isImage()=image
 fun getSendTalker()=talker;fun bodyContent()=content;fun isGroupChat()=talker.endsWith("@chatroom")
 fun isAtMe(self:String)=false;fun isNotifyAll()=false;fun isAnnounceAll()=false;fun getMsgSource()=""
}
