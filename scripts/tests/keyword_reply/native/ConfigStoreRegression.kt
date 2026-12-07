package com.aeonlab.toolkit.hooks.items.keywordreply

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.file.Files

fun runConfigStoreRegression(): Int {
    var checks = 0
    fun verify(ok: Boolean, name: String) { check(ok) { name }; checks++ }
    val root = Files.createTempDirectory("keyword-store-").toFile()
    try {
        val directory = File(root, "native")
        val store = KeywordReplyConfigStore(directory)
        verify(store.load() == null, "empty store has no document")
        val candidate = JSONObject().apply {
            put("version", KeywordReplyLegacyConfig.VERSION)
            put("raw", JSONObject().put("kr_master", "true"))
            put("aiProfiles", JSONObject())
            put("rules", JSONArray().put(JSONObject().apply {
                put("id", "r1")
                put("steps", JSONArray().put(JSONObject().apply {
                    put("id", "r1_0"); put("legacyType", "text"); put("content", "你好")
                }))
            }))
            put("activationReady", true)
        }
        val created = store.initialize(candidate)
        verify(created.revision == 0L, "first initialize starts at revision zero")
        verify(!created.snapshot.getBoolean("activationReady"), "editing never grants activation")
        verify(store.load()!!.snapshot.getJSONArray("rules").length() == 1, "document persisted")
        // 再次初始化不能覆盖已有编辑结果。
        val second = store.initialize(JSONObject().apply {
            put("version", KeywordReplyLegacyConfig.VERSION)
            put("raw", JSONObject())
            put("aiProfiles", JSONObject())
            put("rules", JSONArray())
        })
        verify(second.revision == 0L && second.snapshot.getJSONArray("rules").length() == 1, "initialize keeps existing edits")

        val edited = JSONObject(created.snapshot.toString())
        edited.getJSONArray("rules").getJSONObject(0).put("keyword", "hello")
        val saved = store.save(created.revision, edited)
        verify(saved.revision == 1L, "save increments revision")
        verify(saved.snapshot.getJSONArray("rules").getJSONObject(0).getString("keyword") == "hello", "edit persisted")
        verify(store.load()!!.revision == 1L, "revision reloaded")
        verify(runCatching { store.save(created.revision, edited) }.isFailure, "stale revision rejected")

        val duplicate = JSONObject(saved.snapshot.toString())
        duplicate.getJSONArray("rules").put(JSONObject(saved.snapshot.getJSONArray("rules").getJSONObject(0).toString()))
        verify(runCatching { store.save(saved.revision, duplicate) }.isFailure, "duplicate rule id rejected")
        verify(store.load()!!.revision == 1L, "rejected save leaves revision untouched")

        val blankStep = JSONObject(saved.snapshot.toString())
        blankStep.getJSONArray("rules").getJSONObject(0).getJSONArray("steps").getJSONObject(0).put("id", "")
        verify(runCatching { store.save(saved.revision, blankStep) }.isFailure, "blank step id rejected")

        val corrupt = File(directory, "config.json")
        corrupt.writeText("""{"storeVersion":99,"revision":0,"snapshot":{}}""")
        verify(runCatching { store.load() }.isFailure, "unknown store version rejected")
        corrupt.writeText("not-json")
        verify(runCatching { store.load() }.isFailure, "corrupt store rejected")
        verify(directory.listFiles()!!.none { it.name.endsWith(".tmp") }, "no temporary files left behind")
    } finally { root.deleteRecursively() }
    return checks
}