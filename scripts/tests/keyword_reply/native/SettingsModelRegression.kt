package com.aeonlab.toolkit.hooks.items.keywordreply

import org.json.JSONArray
import org.json.JSONObject

fun runSettingsModelRegression(): Int {
    var checks = 0
    fun verify(ok: Boolean, name: String) { check(ok) { name }; checks++ }
    val base = JSONObject().apply {
        put("version", KeywordReplyLegacyConfig.VERSION)
        put("raw", JSONObject().put("kr_master", "true").put("kr_bot_enable", "false"))
        put("aiProfiles", JSONObject().put("默认", JSONObject().put("apiKey", "k")
            .put("apiUrl", "https://example.test/v1").put("modelName", "m")))
        put("textAiProfile", "默认")
        put("rules", JSONArray().put(JSONObject().apply {
            put("id", "r1"); put("name", "规则一"); put("enabled", true); put("keyword", "你好")
            put("excludedKeywords", ""); put("legacyWordBoundary", false); put("cooldownSeconds", 0L)
            put("steps", JSONArray().put(JSONObject().apply {
                put("id", "r1_1"); put("enabled", true); put("mode", 0)
                put("legacyType", "text"); put("content", "在的")
            }))
        }))
        put("activationReady", false)
    }
    val model = KeywordReplySettingsModel(base)
    verify(model.ruleCount() == 1, "existing rule loaded")
    verify(model.issues().isEmpty(), "clean config has no issues")

    val added = model.addRule()
    verify(added == 1 && model.ruleCount() == 2, "rule appended")
    verify(model.rule(added).getString("id") != "r1", "new rule id unique")
    model.setRuleText(added, "keyword", "在吗,在么")
    model.setRuleWordBoundary(added, true)
    model.setRuleCooldown(added, 999_999L)
    verify(model.rule(added).getString("keyword") == "在吗,在么", "keyword written")
    verify(model.rule(added).getBoolean("legacyWordBoundary"), "word boundary written")
    verify(model.rule(added).getLong("cooldownSeconds") == 999_999L, "cooldown clamped")

    val step = model.addStep(added)
    verify(step == 0 && model.stepCount(added) == 1, "step appended")
    model.setStepType(added, step, "netImage")
    verify(model.step(added, step).getInt("mode") == -1, "network type keeps unknown mode")
    verify(model.step(added, step).getBoolean("requiresNetwork"), "network type flagged")
    model.setStepType(added, step, "image1")
    verify(model.step(added, step).getInt("mode") == 1, "local image mode mapped")
    verify(!model.step(added, step).getBoolean("requiresNetwork"), "local type not network")
    verify(runCatching { model.setStepType(added, step, "futureType") }.isFailure, "unknown type rejected")
    model.setStepContent(added, step, "/sdcard/a.jpg")
    verify(model.step(added, step).getString("content") == "/sdcard/a.jpg", "content written")

    val moved = model.moveRule(added, -1)
    verify(moved == 0 && model.rule(0).getString("keyword") == "在吗,在么", "rule moved up")
    verify(model.moveRule(0, -1) == 0, "move beyond bounds is no-op")
    model.removeStep(0, 0)
    verify(model.stepCount(0) == 0, "step removed")
    model.removeRule(1)
    verify(model.ruleCount() == 1, "rule removed")

    model.setRawBool("kr_bot_enable", true)
    verify(model.rawBool("kr_bot_enable"), "raw bool written")
    verify(runCatching { model.setRaw("unknown_key", "x") }.isFailure, "unknown raw key rejected")
    verify(model.rawString("kr_master") == "true", "raw preserved")

    model.setTextAiProfile("默认")
    verify(model.textAiProfile() == "默认", "ai profile selected")
    verify(model.aiProfileNames() == listOf("默认"), "ai profile listed")
    model.setConversationPrompt("room@chatroom", "你是群助手")
    verify(model.conversationPrompt("room@chatroom") == "你是群助手", "conversation prompt written")
    model.setConversationPrompt("room@chatroom", "")
    verify(model.conversationTalkers().isEmpty(), "blank prompt removes entry")

    // 机器人开启但档案缺字段时必须提前报错，而不是保存后才发现无法激活。
    val broken = JSONObject(base.toString())
    broken.getJSONObject("raw").put("kr_bot_enable", "true")
    broken.getJSONObject("aiProfiles").getJSONObject("默认").put("apiKey", "")
    verify(KeywordReplySettingsModel(broken).issues().any { it.contains("AI 接口配置") }, "missing ai key reported")

    model.snapshot.put("conversationSettings", JSONObject().put("room", JSONObject().put("other", "保留")))
    model.setConversationPrompt("room", "提示")
    verify(model.snapshot.getJSONObject("conversationSettings").getJSONObject("room").getString("other") == "保留", "prompt update preserves sibling fields")
    model.setConversationPrompt("room", "")
    verify(model.snapshot.getJSONObject("conversationSettings").getJSONObject("room").getString("other") == "保留", "prompt removal preserves sibling fields")

    val created = model.addAiProfile()
    verify(model.aiProfileNames().contains(created), "new AI profile listed")
    model.setAiField(created, "modelName", "new-model")
    verify(model.aiProfile(created).getString("modelName") == "new-model", "AI field edited")
    verify(runCatching { model.setAiField(created, "unknown", "x") }.isFailure, "unknown AI field rejected")
    verify(runCatching { model.setTextAiProfile("missing") }.isFailure, "missing binding rejected")
    verify(runCatching { model.removeAiProfile("默认") }.isFailure, "bound text profile deletion rejected")
    model.snapshot.put("visionAiProfile", created)
    verify(runCatching { model.removeAiProfile(created) }.isFailure, "bound vision profile deletion rejected")
    model.snapshot.remove("visionAiProfile")
    model.removeAiProfile(created)
    verify(created !in model.aiProfileNames(), "unbound profile removed")
    model.setRawBool("kr_sign_enable", true)
    model.setRaw("kr_sign", "签名")
    verify(model.rawBool("kr_sign_enable") && model.rawString("kr_sign") == "签名", "signature configuration editable")

    // 编辑模型不能修改原对象，避免页面未保存就污染运行端快照。
    verify(base.getJSONArray("rules").length() == 1, "source snapshot untouched")
    return checks
}
