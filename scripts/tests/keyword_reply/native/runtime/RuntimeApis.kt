package com.aeonlab.toolkit.hooks.api.core
import com.aeonlab.toolkit.hooks.api.message.WeChatMessageChangeApi
object WeChatApis {
 @Volatile var self="self"
 @Volatile var sent=0
 var result=true
 val contents=java.util.concurrent.CopyOnWriteArrayList<String>()
 val changes=WeChatMessageChangeApi()
 fun message()=Messages();fun contact()=Contacts();fun media():Media?=Media()
 class Messages {fun changes():WeChatMessageChangeApi?=changes;fun sender():Sender?=Sender()}
 class Contacts {fun account():Account?=Account();fun contacts():People?=People();fun chatrooms():Rooms?=Rooms()}
 class Account {fun selfWxId()=self}
 class People {fun isFriend(id:String)=true;fun getDisplayName(id:String)=id}
 class Rooms {fun inviteChatroomMember(group:String,member:String)=record("invite:$group:$member")}
 class Sender {
  fun sendText(talker:String,text:String)=record("text:$talker:$text")
  fun sendAt(talker:String,member:String,text:String)=record("at:$talker:$member:$text")
  fun sendShareCard(talker:String,id:String)=record("card:$talker:$id")
 }
 class Media {
  fun sendImage(talker:String,path:String)=record("image:$path")
  fun sendVoice(talker:String,path:String)=record("voice:$path")
  fun sendEmoji(talker:String,path:String)=record("emoji:$path")
  fun sendFile(talker:String,path:String,title:String)=record("file:$path")
  fun sendFavorite(talker:String,id:String)=record("favorite:$id")
  fun videos():Videos?=Videos()
 }
 class Videos {fun send(talker:String,path:String)=record("video:$path")}
 fun record(value:String):Boolean {contents+=value;if(result)sent++;return result}
}