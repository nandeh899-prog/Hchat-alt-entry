package com.aeonlab.toolkit.hooks.items.autoreply

import com.sun.net.httpserver.HttpServer
import org.json.JSONObject
import java.net.InetSocketAddress
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

fun main() {
    var checks = 0
    fun verify(ok: Boolean, name: String) { check(ok) { name }; checks++ }
    val bodies = Collections.synchronizedList(mutableListOf<JSONObject>())
    val paths = Collections.synchronizedList(mutableListOf<String>())
    val reached = CountDownLatch(1)
    val release = CountDownLatch(1)
    val workers = Executors.newCachedThreadPool()
    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    server.executor = workers
    server.createContext("/") { exchange ->
        val body = JSONObject(exchange.requestBody.bufferedReader().use { it.readText() })
        bodies.add(body); paths.add(exchange.requestURI.path)
        val messages = body.getJSONArray("messages")
        val content = messages.getJSONObject(messages.length() - 1).get("content")
        val question = if (content is org.json.JSONArray) content.getJSONObject(0).getString("text") else content.toString()
        if (question == "hold") { reached.countDown(); check(release.await(10, TimeUnit.SECONDS)) }
        val stream = body.optBoolean("stream")
        val fail = question == "fallback" && stream
        val text = if (question == "spaces" && stream) {
            listOf("hello", " ", "world", "\n").joinToString("\n\n") { piece ->
                "data: " + JSONObject().put("choices", org.json.JSONArray().put(
                    JSONObject().put("delta", JSONObject().put("content", piece))))
            } + "\n\ndata: [DONE]\n\n"
        } else if (fail) "unsupported" else if (stream)
            "data: {\"choices\":[{\"delta\":{\"content\":\"OK\"}}]}\n\ndata: [DONE]\n\n"
        else "{\"choices\":[{\"message\":{\"content\":\"OK\"}}]}"
        val bytes = text.toByteArray()
        exchange.sendResponseHeaders(if (fail) 400 else 200, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
        exchange.close()
    }
    server.start()
    try {
        val config = AutoReplyAiConfig("test", "http://127.0.0.1:${server.address.port}", "/custom/completions", "model", "prompt", 2, false)
        fun request(question: String, account: String = "a", purpose: String = "keyword", talker: String = "chat", c: AutoReplyAiConfig = config) =
            AiReplyService.request(account, purpose, talker, c, question)
        fun lastCount() = bodies.last().getJSONArray("messages").length()
        verify(request("first") == "OK", "text response")
        verify(lastCount() == 2, "system and current question")
        verify(request("second") == "OK" && lastCount() == 4, "multi turn")
        verify(request("third") == "OK" && lastCount() == 6, "two retained turns")
        verify(request("fourth") == "OK" && lastCount() == 6, "bounded history")
        verify(request("other account", account = "b") == "OK" && lastCount() == 2, "account isolation")
        verify(request("other purpose", purpose = "auto_reply") == "OK" && lastCount() == 2, "purpose isolation")
        verify(request("other chat", talker = "other") == "OK" && lastCount() == 2, "talker isolation")
        verify(request("other model", c = config.copy(model = "other")) == "OK" && lastCount() == 2, "model isolation")
        verify(request("other key", c = config.copy(apiKey = "other")) == "OK" && lastCount() == 2, "credential isolation")
        verify(request("other persona", c = config.copy(systemPrompt = "other")) == "OK" && lastCount() == 2, "persona isolation")
        verify(request("zero one", c = config.copy(contextLimit = 0)) == "OK" && lastCount() == 2, "zero context still includes question")
        verify(request("zero two", c = config.copy(contextLimit = 0)) == "OK" && lastCount() == 2, "zero context not retained")
        verify(request("stream", c = config.copy(stream = true)) == "OK", "SSE response")
        verify(request("spaces", c = config.copy(stream = true)) == "hello world", "SSE whitespace tokens retained")
        val image = "data:image/png;base64,aGVsbG8="
        verify(AiReplyService.request("a", "vision", "chat", config, "describe", listOf(image)) == "OK", "vision request")
        val parts = bodies.last().getJSONArray("messages").getJSONObject(1).getJSONArray("content")
        verify(parts.getJSONObject(0).getString("text") == "describe" && parts.getJSONObject(1).getJSONObject("image_url").getString("url") == image, "multimodal wire schema")
        verify(AiReplyService.request("a", "vision", "chat", config, "again", listOf("https://example.com/image.png")) == "OK", "remote image accepted")
        verify(bodies.last().getJSONArray("messages").getJSONObject(1).get("content") is String, "previous base64 not retained")
        val imageCount = bodies.size
        for (bad in listOf("file:///tmp/image.png", "data:image/png;base64,??==", "https://user:secret@example.com/a", "data:text/plain;base64,aGVsbG8=")) {
            verify(AiReplyService.request("a", "vision", "chat", config, "invalid", listOf(bad)).isEmpty(), "bad image rejected")
        }
        verify(AiReplyService.request("a", "vision", "chat", config, "too many", List(5) { image }).isEmpty() && bodies.size == imageCount, "invalid image never requested")
        val canceledCount = bodies.size
        verify(AiReplyService.request("a", "cancel", "chat", config, "cancel", valid = { false }).isEmpty() && bodies.size == canceledCount, "cancel before HTTP")
        var allowed = true
        verify(AiReplyService.request("a", "cancel", "chat", config.copy(stream = true), "fallback", valid = {
            if (bodies.size > canceledCount) allowed = false
            allowed
        }).isEmpty() && bodies.size == canceledCount + 1, "cancel suppresses fallback request")
        val before = bodies.size
        verify(request("fallback", c = config.copy(stream = true)) == "OK", "stream to nonstream fallback")
        verify(bodies.size == before + 2 && bodies[before].getJSONArray("messages").toString() == bodies[before + 1].getJSONArray("messages").toString(), "fallback reuses request prefix")
        verify(paths.all { it == "/custom/completions" }, "custom path preserved")
        val count = bodies.size
        verify(request("no account", account = "").isEmpty() && bodies.size == count, "unknown account never requests")
        var late = "not-complete"
        val done = CountDownLatch(1)
        workers.execute { try { late = request("hold") } finally { done.countDown() } }
        verify(reached.await(10, TimeUnit.SECONDS), "request in flight")
        AiReplyService.clear(); release.countDown()
        verify(done.await(10, TimeUnit.SECONDS), "inflight completed")
        verify(late.isEmpty(), "clear discards late result")
        verify(request("after clear") == "OK" && lastCount() == 2, "clear removes history")
        checks += runCompatibilityRegression()
        checks += com.aeonlab.toolkit.hooks.items.keywordreply.runBotAiRegression()
        println("AiReplyService local HTTP: $checks assertions passed")
    } finally {
        release.countDown()
        server.stop(0)
        workers.shutdownNow()
    }
}