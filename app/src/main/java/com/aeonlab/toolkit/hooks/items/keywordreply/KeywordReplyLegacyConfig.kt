package com.aeonlab.toolkit.hooks.items.keywordreply

import org.json.JSONArray
import org.json.JSONObject
import java.util.Properties

/** 旧配置无损转换，只生成候选快照，不修改旧文件、不启用发送入口。 */
internal object KeywordReplyLegacyConfig {
    const val VERSION = 2
    private val modes = mapOf(
        "text" to 0, "image1" to 1, "localAudio" to 2, "gif" to 4,
        "video" to 5, "card" to 6, "file" to 7, "groupCard" to 8, "favorite" to 13
    )
    private val networkTypes = setOf("netText", "netImage", "netGif", "netVideo", "netAudio")

    fun convert(properties: Properties): JSONObject {
        val raw = JSONObject()
        properties.stringPropertyNames().sorted().forEach { raw.put(it, properties.getProperty(it)) }
        val rules = JSONArray()
        val issues = JSONArray()
        val source = properties.getProperty("kr_rules", "[]").ifBlank { "[]" }
        // 坏 JSON 不能被当成“零条规则”写入成功标记。
        val legacyRules = JSONArray(source)
        val ids = HashSet<String>()
        for (index in 0 until legacyRules.length()) {
            val old = legacyRules.getJSONObject(index)
            val originalId = old.optString("id").ifBlank { "row_$index" }
            var id = "keyword_legacy_$originalId"
            if (!ids.add(id)) {
                id += "_row_$index"
                check(ids.add(id)) { "旧规则 ID 冲突: $originalId" }
                issues.put("第 ${index + 1} 条规则 ID 重复，已分配独立 ID")
            }
            val steps = JSONArray()
            val contents = if (old.has("contents")) old.getJSONArray("contents") else JSONArray().put(
                JSONObject().put("type", old.optString("replyType", "text"))
                    .put("content", old.optString("replyContent", old.optString("content", "")))
            )
            for (stepIndex in 0 until contents.length()) {
                val item = contents.getJSONObject(stepIndex)
                val type = item.optString("type", "text")
                val mode = modes[type]
                if (mode == null && type !in networkTypes) {
                    issues.put("规则 $originalId 的第 ${stepIndex + 1} 项尚未支持类型: $type")
                }
                steps.put(JSONObject().apply {
                    put("id", "${id}_$stepIndex")
                    put("enabled", item.optBoolean("enabled", true))
                    put("mode", mode ?: -1)
                    put("legacyType", type)
                    put("content", item.optString("content", ""))
                    put("delayMs", 0)
                    put("randomDelay", false)
                    put("requiresNetwork", type in networkTypes)
                    put("legacy", JSONObject(item.toString()))
                })
            }
            val fullMatch = old.optBoolean("fullMatch", false)
            val coolEnabled = old.optBoolean("coolEnable", false)
            val coolSeconds = if (coolEnabled) old.optLong("coolTime", 60L).takeIf { it > 0L } ?: 60L else 0L
            rules.put(JSONObject().apply {
                put("id", id)
                put("name", old.optString("name").ifBlank { "关键词规则 ${index + 1}" })
                put("enabled", old.optBoolean("enabled", true))
                put("keyword", old.optString("keyword", ""))
                put("excludedKeywords", old.optString("excludedKeywords", ""))
                // 词边界策略独立记录，不能误转换为原生 MATCH_EXACT。
                put("matchType", 0)
                put("legacyWordBoundary", fullMatch)
                put("cooldownSeconds", coolSeconds.coerceAtMost(Long.MAX_VALUE / 1000L))
                put("cooldownScope", "rule")
                put("selectionPolicy", "random_one")
                put("steps", steps)
                put("legacy", JSONObject(old.toString()))
            })
        }
        return JSONObject().apply {
            put("version", VERSION)
            put("raw", raw)
            put("rules", rules)
            val ai = KeywordReplyAiImport.plan(properties, JSONObject(), "")
            put("aiProfiles", ai.profiles)
            put("textAiProfile", ai.textName ?: JSONObject.NULL)
            put("visionAiProfile", ai.visionName ?: JSONObject.NULL)
            put("issues", issues)
            // AI、音乐、每日计数等全部键保留，适配完成后才能激活。
            put("activationReady", false)
        }
    }
}
