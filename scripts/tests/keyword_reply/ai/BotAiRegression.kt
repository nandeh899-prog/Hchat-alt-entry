package com.aeonlab.toolkit.hooks.items.keywordreply

import com.sun.net.httpserver.HttpServer
import org.json.JSONObject
import org.json.JSONArray
import java.net.InetSocketAddress
import java.util.Properties
import java.util.Collections
import java.util.concurrent.Executors

fun runBotAiRegression(): Int {
    var checks = 0
    fun verify(ok: Boolean, name: String) { check(ok) { name }; checks++ }
    val bodies = Collections.synchronizedList(mutableListOf<JSONObject>())
    val paths = Collections.synchronizedList(mutableListOf<String>())
    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    val workers = Executors.newCachedThreadPool(); server.executor = workers
    var answer = "回答"
    server.createContext("/") { exchange ->
        paths.add(exchange.requestURI.toString())
        bodies.add(JSONObject(exchange.requestBody.bufferedReader().use {it.readText()}))
        val response = JSONObject().put("choices", JSONArray().put(JSONObject().put("message", JSONObject().put("content",answer)))).toString().toByteArray()
        exchange.sendResponseHeaders(200, response.size.toLong()); exchange.responseBody.use {it.write(response)}; exchange.close()
    }
    server.start()
    try {
        val props = Properties().apply {
            setProperty("rai_deepseek_api_key", "local-test")
            setProperty("rai_custom_api_url", "http://127.0.0.1:${server.address.port}/custom/chat?test=1")
            setProperty("rai_custom_model_name", "exact-model")
            setProperty("rai_user_custom_persona", "原有自定义人设")
            setProperty("rai_bot_custom_name", "小助理")
            setProperty("kr_bot_enable", "true")
        }
        val snapshot = KeywordReplyLegacyConfig.convert(props)
        val ai = KeywordReplyBotAi(snapshot)
        val input = KeywordReplyPolicy.Input("self", "room", "member", "#hello", true, false, false, false, true, "", 0, 0, "小明")
        val item = KeywordReplyBotDispatcher.Request(input, false, "hello", "成员甲: 你好")
        verify(ai.request(item) {true} == "回答", "real bot AI adapter response")
        verify(paths.last() == "/custom/chat?test=1", "legacy exact URL path and query preserved")
        verify(bodies.last().getString("model") == "exact-model", "configured model preserved")
        var messages = bodies.last().getJSONArray("messages")
        verify(messages.length() == 2 && messages.getJSONObject(0).getString("content").contains("原有自定义人设"), "persona used")
        verify(messages.getJSONObject(0).getString("content").contains("小助理"), "bot name used")
        verify(messages.getJSONObject(1).getString("content").contains("成员甲: 你好") && messages.getJSONObject(1).getString("content").contains("小明"), "named context and sender used")
        verify(ai.request(item.copy(direct = true)) {true} == "回答", "direct adapter response")
        messages = bodies.last().getJSONArray("messages")
        verify(!messages.getJSONObject(0).getString("content").contains("原有自定义人设") && messages.getJSONObject(0).getString("content").contains("300"), "direct prompt isolated")
        snapshot.put("conversationSettings", JSONObject().put("room", JSONObject().put("custom_prompt", "会话专用人设")))
        val custom = KeywordReplyBotAi(snapshot)
        verify(custom.request(item) {true} == "回答", "conversation persona response")
        verify(bodies.last().getJSONArray("messages").getJSONObject(0).getString("content").contains("会话专用人设"), "conversation persona overrides global")
        snapshot.getJSONObject("aiProfiles").getJSONObject(snapshot.getString("textAiProfile")).put("apiKey", "changed")
        verify(ai.request(item) {true} == "回答", "AI adapter owns snapshot copy")
        verify(bodies.last().getJSONArray("messages").length() == 2, "service does not duplicate dispatcher history")
        val count = bodies.size
        verify(ai.request(item) {false}.isEmpty() && bodies.size == count, "canceled adapter never requests")
        verify(KeywordReplyBotAi(JSONObject()).request(item) {true}.isEmpty() && bodies.size == count, "missing profile fails closed")
        val replies = Collections.synchronizedList(mutableListOf<String>())
        KeywordReplyBotDispatcher(props, {"self"}, ai::request,
            {_, text, valid -> if (valid()) {replies.add(text); true} else false}, {_, _, _ -> false}, {throw it}).use { dispatcher ->
            verify(dispatcher.receive(input) {true} == KeywordReplyBotDispatcher.Result.QUEUED, "real AI dispatcher queued")
            verify(dispatcher.awaitIdle(), "real AI dispatcher completed")
            verify(replies == listOf("回答") && bodies.size == count + 1, "merge to real HTTP to send callback chain")
        }
        snapshot.getJSONObject("raw").put("rai_enable_girlfc_plugin","true")
        snapshot.getJSONObject("raw").put("rai_girlfc_default", "true")
        val musicAi=KeywordReplyBotAi(snapshot)
        val musicItem=item.copy(question="请发一首女生翻唱的晴天")
        answer="{\"requested\":true,\"keyword\":\"晴天\",\"girl\":true,\"voice\":true}"
        verify(musicAi.musicCommand(musicItem){true}=="语音点歌 女生翻唱 晴天", "real HTTP intent produces playable girl command")
        verify(bodies.last().getJSONArray("messages").getJSONObject(0).getString("content").contains("JSON"), "music classification uses action prompt instead of persona")
        answer="""{"requested":true,"keyword":"晴天","girl":false,"voice":false}"""
        verify(musicAi.musicCommand(musicItem.copy(question="给我放一首晴天")){true}=="点歌 晴天", "girl default never upgrades card delivery")
        val beforeIntent=bodies.size
        verify(musicAi.musicCommand(item){true}==null && bodies.size==beforeIntent, "nonmusic chat does not make an extra AI request")
        verify(musicAi.musicCommand(musicItem){false}==null && bodies.size==beforeIntent, "canceled intent does not request")
        answer="{\"requested\":false}"
        verify(musicAi.musicCommand(musicItem){true}==null, "AI decline never becomes music command")
        answer="malformed"
        verify(musicAi.musicCommand(musicItem){true}==null, "invalid real HTTP action rejected")
            val xSnapshot=JSONObject().put("raw",JSONObject().put("kr_bot_enable","true").put("rai_use_xiaozhi","true"))
            .put("version", KeywordReplyLegacyConfig.VERSION).put("rules",JSONArray())
        verify(KeywordReplyActivation.issues(xSnapshot).isEmpty(), "Xiaozhi needs no separate AI profile")
        val calls=mutableListOf<Pair<String,String>>()
        val xAi=KeywordReplyBotAi(xSnapshot) { _, purpose, question, valid ->
            check(valid());calls.add(purpose to question)
            when(purpose) { "keyword_music_intent" -> """{"requested":true,"keyword":"晴天","voice":false}"""; "keyword_emotion" -> "happy"; else -> "小智回答" }
        }
        val httpBefore=bodies.size
        verify(xAi.request(item){true}=="小智回答", "Xiaozhi request without profile")
        verify(calls.last().first=="keyword_chat" && calls.last().second.contains("成员甲"), "Xiaozhi receives named context")
        verify(xAi.request(item.copy(direct=true)){true}=="小智回答" && calls.last().second.contains("300"), "Xiaozhi direct question prompt")
        verify(xAi.musicCommand(musicItem){true}=="点歌 晴天" && calls.last().second.contains("只输出 JSON"), "Xiaozhi music intent routes through adapter")
        verify(xAi.emotion(item){true}=="happy", "Xiaozhi emotion routes through adapter")
        verify(bodies.size==httpBefore, "Xiaozhi never requests OpenAI endpoint")
        val realRequests = mapOf("@ 其他昵称\u2005我想听语音的心太软" to "语音点歌 心太软","@ 小助理\u2005我想听语音的心太软" to "语音点歌 心太软","@小助理\u2005我想听语音的心太软" to "语音点歌 心太软",
            "@小助理\u2005我想听心太软" to "点歌 心太软",
            "@ 我想听语音的心太软" to "语音点歌 心太软",
            "给我发个语音版心太软" to "语音点歌 心太软",
            "@小助理\u2005发首月亮之上听听" to "点歌 月亮之上")
        realRequests.forEach { (question, expected) ->
            val before = calls.size
            verify(xAi.musicCommand(item.copy(question=question)){true} == expected && calls.size == before, "real mention local music: $question")
        }
        val integrated = Properties().apply { setProperty("kr_bot_enable", "true"); setProperty("rai_enable_music_plugin", "true"); setProperty("rai_bot_custom_name", "小助理") }
        val musicSent = mutableListOf<String>()
        var chatRequests = 0
        KeywordReplyBotDispatcher(integrated, {"self"}, {_,_-> chatRequests++; "wrong"}, {_,_,_->true},
            {_,command,_->musicSent.add(command);true}, {throw it}, musicMatches={it.startsWith("点歌") || it.startsWith("语音点歌")}, resolveMusic=xAi::musicCommand).use { dispatcher ->
            realRequests.forEach { (question, expected) ->
                dispatcher.receive(input.copy(content=question, atMe=true)){true}
                verify(dispatcher.awaitIdle() && musicSent.lastOrNull()==expected, "real dispatcher mention delivery: $question")
            }
            verify(chatRequests==0, "real music requests never enter chat or TTS")
        }
        verify(KeywordReplyMusicPolicy.intentCommand("""{"requested":true,"keyword":"晴天","voice":false}""", false, true)=="语音点歌 晴天", "explicit voice wins over model card")
        verify(com.aeonlab.toolkit.hooks.items.musicorder.MusicKeyword.isPlaceholder("正在执行 Search music，请稍候"), "embedded tool action is not spoken")
        val localBefore=calls.size
        verify(xAi.musicCommand(musicItem.copy(question="我想听晴天")){true}=="点歌 晴天" && calls.size==localBefore, "explicit title skips Xiaozhi network")
        verify(musicAi.musicCommand(musicItem.copy(question="语音唱首月亮之上")){true}=="语音点歌 月亮之上", "explicit voice title skips self-hosted model")
        var correctionCalls=0
        val correctedAi=KeywordReplyBotAi(xSnapshot){ _,_,question,_ ->
            correctionCalls++
            if(correctionCalls==1) "语音 Search music" else """{"requested":true,"keyword":"晴天","voice":false}"""
        }
        verify(correctedAi.musicCommand(musicItem){true}=="点歌 晴天" && correctionCalls==2, "tool placeholder corrected once")
        var rejectCalls=0
        val rejectAi=KeywordReplyBotAi(xSnapshot){ _,_,_,_ -> rejectCalls++; """{"requested":false}""" }
        verify(rejectAi.musicCommand(musicItem){true}==null && rejectCalls==1, "explicit refusal never retried")
        var brokenCalls=0
        val brokenAi=KeywordReplyBotAi(xSnapshot){ _,_,_,_ -> brokenCalls++; "Search music" }
        verify(brokenAi.musicCommand(musicItem){true}==null && brokenCalls==2, "correction is bounded on broken models")
        val callsBefore=calls.size
        verify(xAi.request(item){false}.isEmpty() && calls.size==callsBefore, "Xiaozhi cancel before request")
        var stillValid=true
        val late=KeywordReplyBotAi(xSnapshot){ _,_,_,_ -> stillValid=false; "晚到结果" }
        verify(late.request(item){stillValid}.isEmpty(), "Xiaozhi drops canceled late result")
        xSnapshot.getJSONObject("raw").put("rai_use_xiaozhi","false")
        verify(KeywordReplyActivation.issues(xSnapshot).any {it.contains("AI 接口")}, "disabling Xiaozhi restores profile validation")
} finally {server.stop(0); workers.shutdownNow()}
    return checks
}