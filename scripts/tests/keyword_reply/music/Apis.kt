package com.aeonlab.toolkit.hooks.api.core
import java.io.File
object WeChatApis {
 var nickname = ""; var roomNickname = ""
 var cards = 0; var voices = 0; var cardResult = true; var voiceResult = true
 var thumb: ByteArray? = null; var appId = ""; var voicePath = ""; var singer = ""; var duringCard: () -> Unit = {}
 @Volatile var account = "self"
 fun message() = MessageApi()
 class MessageApi {
  fun changes(): com.aeonlab.toolkit.hooks.api.message.WeChatMessageChangeApi? = com.aeonlab.toolkit.hooks.api.message.WeChatMessageChangeApi()
  fun local(): Local? = Local()
  fun sender(): Sender? = Sender()
 }
 class Local { fun insertSystemMessage(talker: String, content: String, time: Long) {} }
 var avatarUrl = ""
 var urlOnlyCalls = 0
 var lastXml = ""
 class Sender {
  fun sendXmlWithoutThumbnail(talker: String, xml: String): Boolean {
   urlOnlyCalls++; thumb = null; lastXml = xml; cards++; duringCard(); return cardResult
  }
  fun sendXml(talker: String, xml: String, thumbData: ByteArray?): Boolean {
   thumb = thumbData
   lastXml = xml; cards++; duringCard(); return cardResult
  }
  fun sendQuote(talker: String, id: Long, text: String) = true; fun sendText(talker: String, text: String) = true }
 fun contact() = Contact()
 fun interaction() = Interaction()
 fun media(): Media? = Media()
 class Account { fun selfWxId() = account }
 class Contact { fun account(): Account? = Account(); fun contacts(): Contacts? = Contacts(); fun chatrooms(): Rooms? = Rooms() }
 class Contacts {
  fun getAvatarUrl(sender: String, high: Boolean) = WeChatApis.avatarUrl
  fun getContact(sender: String): Person? = Person()
  fun getGroupMemberDisplayName(talker: String, sender: String) = ""
 }
 class Person { val remarkName = ""; val nickname get() = WeChatApis.nickname }
 class Rooms { fun getRoomDisplayName(talker: String, sender: String) = roomNickname }
 class ChatPage { fun currentTalker() = "friend" }
 class Interaction { fun chatPage(): ChatPage? = ChatPage(); fun media(): Sharing? = Sharing() }
 class Sharing {
  fun shareMusicWithMetadata(t: String, title: String, artist: String, land: String, play: String,
   lyric: String, cover: String, thumb: ByteArray?, app: String): Boolean {
    cards++; singer = artist; WeChatApis.thumb = thumb; appId = app; duringCard(); return cardResult
   }
 }
 class Media { fun voices(): Voices? = Voices() }
 class Voices {
  fun canSendSilently() = true
  fun send(t: String, path: String): Boolean {
   check(File(path).isFile); voicePath = path; voices++; return voiceResult
  }
 }
}
