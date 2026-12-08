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
        val musicAi=KeywordReplyBotAi(snapshot)
        val musicItem=item.copy(question="请发一首女生翻唱的晴天")
        answer="{\"requested\":true,\"keyword\":\"晴天\",\"girl\":true,\"voice\":true}"
        verify(musicAi.musicCommand(musicItem){true}=="语音点歌 女生翻唱 晴天", "real HTTP intent produces playable girl command")
        verify(bodies.last().getJSONArray("messages").getJSONObject(0).getString("content").contains("JSON"), "music classification uses action prompt instead of persona")
        val beforeIntent=bodies.size
        verify(musicAi.musicCommand(item){true}==null && bodies.size==beforeIntent, "nonmusic chat does not make an extra AI request")
        verify(musicAi.musicCommand(musicItem){false}==null && bodies.size==beforeIntent, "canceled intent does not request")
        answer="{\"requested\":false}"
        verify(musicAi.musicCommand(musicItem){true}==null, "AI decline never becomes music command")
        answer="malformed"
        verify(musicAi.musicCommand(musicItem){true}==null, "invalid real HTTP action rejected")
    } finally {server.stop(0); workers.shutdownNow()}
    return checks
}