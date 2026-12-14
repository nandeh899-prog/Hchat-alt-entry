package com.aeonlab.toolkit.hooks.items.autoreply

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.Collections
import java.util.concurrent.Executors
import org.json.JSONArray
import org.json.JSONObject

fun runCompatibilityRegression(): Int {
    var checks = 0
    fun verify(ok: Boolean, name: String) { check(ok) { name }; checks++ }
    val paths = Collections.synchronizedList(mutableListOf<String>())
    val bodies = Collections.synchronizedList(mutableListOf<JSONObject>())
    val auth = Collections.synchronizedList(mutableListOf<String>())
    val releaseDone = java.util.concurrent.CountDownLatch(1)
    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    val workers = Executors.newCachedThreadPool()
    server.executor = workers
    server.createContext("/") { ex ->
        paths.add(ex.requestURI.path)
        auth.add(ex.requestHeaders.getFirst("Authorization").orEmpty())
        var status = 200
        val text = if (ex.requestMethod == "GET") {
            if (ex.requestURI.path == "/denied/models") { status = 401; "{}" }
            else if (ex.requestURI.path == "/broken/models") "broken json"
            else """{"data":[{"id":"model-b"},{"id":" model-a "},{"id":"model-b"},{"id":""}]}"""
        } else {
            val body = JSONObject(ex.requestBody.bufferedReader().use { it.readText() })
            bodies.add(body)
            val responses = ex.requestURI.path.endsWith("/responses")
            if (responses) {
                val stream = body.optBoolean("stream")
                val broken = body.optString("model") == "responses-failed"
                val text = if (broken && stream) "data: {\"type\":\"response.output_text.delta\",\"delta\":\"partial\"}\n\ndata: {\"type\":\"response.incomplete\"}\n\n"
                else if (broken) "{\"status\":\"incomplete\",\"output_text\":\"partial\"}"
                else if (stream) {
                    "data: {\"type\":\"response.output_text.delta\",\"delta\":\"Hello\"}\n\ndata: {\"type\":\"response.output_text.delta\",\"delta\":\" world\"}\n\ndata: {\"type\":\"response.completed\",\"response\":{\"status\":\"completed\",\"output\":[{\"type\":\"message\",\"role\":\"assistant\",\"content\":[{\"type\":\"output_text\",\"text\":\"Hello world\"}]}]}}\n\n"
                } else "{\"status\":\"completed\",\"output\":[{\"type\":\"message\",\"role\":\"assistant\",\"content\":[{\"type\":\"output_text\",\"text\":\"Hello Responses\"}]}]}"
                val bytes = text.toByteArray()
                ex.sendResponseHeaders(200, bytes.size.toLong()); ex.responseBody.use { it.write(bytes) }; ex.close(); return@createContext
            }
            val model = body.getString("model")
            if (model == "hold-done" && !body.optBoolean("stream")) {
                status = 400; "stream required"
            } else if (model == "reject-temperature" && body.has("temperature")) {
                status = 400; """{"error":{"message":"Unsupported parameter: temperature"}}"""
            } else if (model == "reject-other") { status = 400; "unsupported model" }
            else {
                val content: Any = if (model == "array") JSONArray().put(JSONObject().put("type", "text").put("text", "hello"))
                    .put(JSONObject().put("type", "output_text").put("text", " world"))
                    .put(JSONObject().put("type", "image_url").put("text", "ignored")) else "OK"
                val stream = body.optBoolean("stream")
                val field = if (stream && model != "stream-message") "delta" else "message"
                val response = JSONObject().put("choices", JSONArray().put(JSONObject().put(field, JSONObject().put("content", content)))).toString()
                if (stream) "data: $response\n\ndata: [DONE]\n\n" else response
            }
        }
        val data = text.toByteArray()
        if (status == 200 && bodies.lastOrNull()?.optString("model") == "hold-done") {
            ex.sendResponseHeaders(200, 0)
            ex.responseBody.use {
                it.write(data); it.flush()
                releaseDone.await(6, java.util.concurrent.TimeUnit.SECONDS)
            }
            ex.close(); return@createContext
        }
        ex.sendResponseHeaders(status, data.size.toLong())
        ex.responseBody.use { it.write(data) }; ex.close()
    }
    server.start()
    try {
        val base = "http://127.0.0.1:${server.address.port}"
        val cfg = AutoReplyAiConfig("compat-key", base, "/chat/completions", "model", "prompt", 0, false)
        fun ask(c: AutoReplyAiConfig = cfg) = AiReplyService.request("self", "compat", "room", c, "question")
        verify(ask() == "OK" && paths.last() == "/v1/chat/completions", "root URL resolves v1")
        verify(ask(cfg.copy(apiBaseUrl = "$base/v1")) == "OK" && paths.last() == "/v1/chat/completions", "v1 base preserved")
        verify(ask(cfg.copy(apiBaseUrl = "$base/v1", apiPath = "/v1/chat/completions")) == "OK" && paths.last() == "/v1/chat/completions", "duplicate v1 removed")
        verify(ask(cfg.copy(apiBaseUrl = "$base/v1/chat/completions")) == "OK" && paths.last() == "/v1/chat/completions", "full endpoint preserved")
        verify(ask(cfg.copy(apiBaseUrl = "$base/gateway")) == "OK" && paths.last() == "/gateway/chat/completions", "custom gateway prefix preserved")
        verify(ask(cfg.copy(model = "array")) == "hello world", "nonstream text parts parsed")
        verify(ask(cfg.copy(model = "array", stream = true)) == "hello world", "stream text parts parsed")
        verify(ask(cfg.copy(model = "stream-message", stream = true)) == "OK", "stream message content parsed")
        for (stream in listOf(false, true)) {
            val before = bodies.size
            verify(ask(cfg.copy(model = "reject-temperature", stream = stream)) == "OK", "temperature recovery stream=$stream")
            verify(bodies.size == before + 2 && bodies[before].has("temperature") && !bodies[before+1].has("temperature"), "one targeted retry stream=$stream")
            verify(bodies[before].getJSONArray("messages").toString() == bodies[before+1].getJSONArray("messages").toString(), "retry preserves message prefix")
        }
        val before = bodies.size
        verify(ask(cfg.copy(model = "reject-other")).isEmpty() && bodies.size == before + 2, "other 400 only uses existing stream fallback")
        for (suffix in listOf("", "/v1", "/v1/chat/completions")) {
            verify(AiReplyService.listModels(cfg.copy(apiBaseUrl = base + suffix)) == listOf("model-b", "model-a"), "model IDs trimmed and deduplicated")
            verify(paths.last() == "/v1/models" && auth.last() == "Bearer compat-key", "models endpoint and authorization")
        }
        verify(AiReplyService.listModels(cfg.copy(apiBaseUrl = "$base/gateway")).isNotEmpty() && paths.last() == "/gateway/models", "model prefix preserved")
        verify(AiReplyService.listModels(cfg.copy(apiBaseUrl = "$base/denied")).isEmpty(), "models HTTP failure handled")
        verify(AiReplyService.listModels(cfg.copy(apiBaseUrl = "$base/broken")).isEmpty(), "malformed model list handled")
        val responseCfg = cfg.copy(apiBaseUrl = base, apiPath = "/responses")
        verify(AiReplyService.request("self", "responses", "room", responseCfg, "question") == "Hello Responses", "Responses output parsed")
        val responseBody = bodies.last()
        verify(paths.last() == "/v1/responses" && responseBody.has("input") && !responseBody.has("messages") && responseBody.optBoolean("store") == false, "Responses request schema and endpoint")
        verify(AiReplyService.request("self", "responses-stream", "room", responseCfg.copy(stream = true), "question") == "Hello world", "Responses SSE deltas parsed")
        for (baseUrl in listOf("$base/v1", "$base/v1/responses", "$base/gateway")) {
            verify(ask(responseCfg.copy(apiBaseUrl = baseUrl)) == "Hello Responses", "Responses accepts v1, full endpoint and gateway")
        }
        val image = "data:image/png;base64,aGVsbG8="
        verify(AiReplyService.request("self", "responses-image", "room", responseCfg, "describe", listOf(image)) == "Hello Responses", "Responses image accepted")
        val parts = bodies.last().getJSONArray("input").getJSONObject(1).getJSONArray("content")
        verify(parts.getJSONObject(0).getString("type") == "input_text" && parts.getJSONObject(1).getString("type") == "input_image" && parts.getJSONObject(1).getString("image_url") == image, "Responses image wire schema")
        for (stream in listOf(false, true)) verify(ask(responseCfg.copy(model = "responses-failed", stream = stream)).isEmpty(), "Responses failed or incomplete drops partial text")
        val beforeStream = bodies.size
        val done = workers.submit<String> {
            AiReplyService.request("self", "keyword_chat_fallback", "room", cfg.copy(model = "hold-done"), "hello")
        }
        try {
            verify(done.get(3, java.util.concurrent.TimeUnit.SECONDS) == "OK", "DONE returns before HTTP EOF")
            verify(bodies.drop(beforeStream).map { it.optBoolean("stream") } == listOf(false, true), "keyword fallback switches format on rejection")
        } finally { releaseDone.countDown() }
        val beforeIntent = bodies.size
        verify(AiReplyService.request("self", "keyword_music_intent", "room", cfg.copy(model = "reject-other"), "点歌").isEmpty() && bodies.size == beforeIntent + 1, "music intent failure never retries with streaming")
        val seen = paths.size
        verify(AiReplyService.listModels(cfg.copy(apiKey = "")).isEmpty() && paths.size == seen, "missing key sends no model request")
        return checks
    } finally { server.stop(0); workers.shutdownNow() }
}
