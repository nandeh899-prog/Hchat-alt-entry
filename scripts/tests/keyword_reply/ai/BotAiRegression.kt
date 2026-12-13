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
        val body = JSONObject(exchange.requestBody.bufferedReader().use {it.readText()})
        bodies.add(body)
        val response = if (body.optBoolean("stream")) {
            exchange.responseHeaders.set("Content-Type", "text/event-stream")
            ("data: " + JSONObject().put("choices", JSONArray().put(JSONObject().put("delta", JSONObject().put("content",answer)))) + "\n\ndata: [DONE]\n\n").toByteArray()
        } else JSONObject().put("choices", JSONArray().put(JSONObject().put("message", JSONObject().put("content",answer)))).toString().toByteArray()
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
        verify(bodies.size == 1 && bodies.last().optBoolean("stream"), "keyword uses one streaming request despite legacy nonstream profile")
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
        snapshot.getJSONObject("raw").put("rai_enable_music_plugin", "true")
        snapshot.getJSONObject("raw").put("rai_enable_girlfc_plugin", "true")
        val musicAi = KeywordReplyBotAi(snapshot)
        answer = "给你推荐晴天。[MUSIC:晴天 周杰伦]"
        val musicItem = item.copy(question = "你随便给我发一首嗨曲吧")
        val beforeMusic = bodies.size
        verify(musicAi.request(musicItem){true} == answer && bodies.size == beforeMusic + 1, "recommendation uses one normal AI request")
        val system = bodies.last().getJSONArray("messages").getJSONObject(0).getString("content")
        verify(system.contains("会话专用人设") && system.contains("[MUSIC:") && system.contains("不要求用户带点歌指令"), "music action preserves persona and supports natural requests")
        verify(KeywordReplyMusicPolicy.actionCommand(answer, true) == "点歌 晴天 周杰伦", "normal reply produces concrete song action")
        verify(musicAi.request(musicItem.copy(direct=true)){true} == answer, "direct request stays available")
        verify(!bodies.last().getJSONArray("messages").getJSONObject(0).getString("content").contains("[MUSIC:"), "direct prompt has no music actions")
        val xSnapshot = JSONObject().put("raw", JSONObject().put("kr_bot_enable", "true").put("rai_use_xiaozhi", "true").put("rai_enable_music_plugin", "true"))
            .put("version", KeywordReplyLegacyConfig.VERSION).put("rules", JSONArray())
        verify(KeywordReplyActivation.issues(xSnapshot).isEmpty(), "Xiaozhi needs no separate AI profile")
        val calls = mutableListOf<Pair<String,String>>()
        val xAi = KeywordReplyBotAi(xSnapshot) { _, purpose, question, valid ->
            check(valid()); calls.add(purpose to question)
            if (purpose == "keyword_emotion") "happy" else "小智回答[MUSIC:晴天 周杰伦]"
        }
        val httpBefore = bodies.size
        verify(xAi.request(item){true}.contains("[MUSIC:"), "Xiaozhi normal dialogue returns action")
        verify(calls.last().first == "keyword_chat" && calls.last().second.contains("成员甲") && calls.last().second.contains("[MUSIC:"), "Xiaozhi gets context and music instructions together")
        verify(xAi.emotion(item){true} == "happy", "Xiaozhi emotion adapter")
        verify(bodies.size == httpBefore, "working Xiaozhi does not duplicate HTTP request")
        val emptyX = KeywordReplyBotAi(xSnapshot){_,_,_,_->""}
        verify(emptyX.request(item){true}.contains("未返回可用结果"), "empty Xiaozhi response produces visible reason")
        val fallbackSnapshot = JSONObject(snapshot.toString())
        fallbackSnapshot.getJSONObject("raw").put("rai_use_xiaozhi", "true")
        val fallback = KeywordReplyBotAi(fallbackSnapshot){_,_,_,_->""}
        val beforeFallback = bodies.size
        answer = "[MUSIC_VOICE:心太软 任贤齐]"
        verify(fallback.request(item.copy(question="我想听语音版的", context="我: [已发送歌曲] 点歌 心太软 任贤齐")){true} == answer, "empty Xiaozhi falls back to configured text profile")
        verify(bodies.size == beforeFallback + 1 && bodies.last().getJSONArray("messages").getJSONObject(1).getString("content").contains("已发送歌曲"), "fallback once with song context")
        val integrated = Properties().apply { setProperty("kr_bot_enable", "true"); setProperty("rai_enable_music_plugin", "true"); setProperty("rai_bot_custom_name", "小助理"); setProperty("rai_context_length", "20") }
        val musicSent = mutableListOf<String>()
        val deliveredText = mutableListOf<String>()
        var chatRequests = 0
        KeywordReplyBotDispatcher(integrated, {"self"}, { req, valid -> chatRequests++; musicAi.request(req, valid) },
            {_, text, _ -> deliveredText.add(text); true}, {_, command, _ -> musicSent.add(command); true}, {throw it},
            musicMatches = { it.startsWith("点歌") || it.startsWith("语音点歌") }).use { dispatcher ->
            answer = "[MUSIC:心太软 任贤齐]"
            dispatcher.receive(input.copy(content="@ 小助理 你随便给我发一首嗨曲吧", atMe=true)){true}
            verify(dispatcher.awaitIdle() && musicSent == listOf("点歌 心太软 任贤齐") && chatRequests == 1, "recommendation normal AI to local send")
            answer = "[MUSIC_VOICE:心太软 任贤齐]"
            dispatcher.receive(input.copy(content="@ 小助理 我想听语音版的", atMe=true)){true}
            verify(dispatcher.awaitIdle() && musicSent.last() == "语音点歌 心太软 任贤齐" && chatRequests == 1, "explicit voice reference reuses sent song without AI")
            verify(musicSent.size == 2, "successful song retained for references")
            verify(deliveredText.isEmpty(), "internal actions never sent as text or TTS")
        }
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