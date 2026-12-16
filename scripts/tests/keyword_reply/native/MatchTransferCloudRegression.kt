package com.aeonlab.toolkit.hooks.items.keywordreply

import org.json.JSONArray
import org.json.JSONObject
import java.util.Properties
import com.aeonlab.toolkit.hooks.items.textvoice.TextVoiceCloudPolicy

fun runMatchTransferCloudRegression(): Int {
    var count = 0
    fun verify(ok: Boolean, name: String) { check(ok) { name }; count++ }
    fun rule(keyword: String, mode: Int = 0) = JSONObject().put("keyword", keyword).put("matchType", mode)
    verify(KeywordReplyPolicy.matches(rule("图"), "发张图"), "contains substring")
    verify(!KeywordReplyPolicy.matches(rule("图"), "发张照片"), "contains missing")
    verify(KeywordReplyPolicy.matches(rule("图", 1), "  图  "), "exact trim")
    verify(!KeywordReplyPolicy.matches(rule("图", 1), "发张图"), "exact rejects longer sentence")
    verify(KeywordReplyPolicy.matches(rule("图", 1), "@我的 名字\u2005图", listOf("我的 名字")), "exact strips mention")
    verify(!KeywordReplyPolicy.matches(rule("图"), "@图片助手\u2005你好", listOf("图片助手")), "mention name cannot trigger")
    verify(KeywordReplyPolicy.matches(rule("图,照片"), "发张照片"), "keyword OR")
    verify(!KeywordReplyPolicy.matches(rule("hello"), "HELLO"), "case sensitive")
    verify(KeywordReplyPolicy.matches(rule("^图{1,3}$", 2), "图图"), "regex comma quantifier")
    verify(!KeywordReplyPolicy.matches(rule("^图{1,3}$", 2), "发张图"), "regex anchors")
    verify(KeywordReplyPolicy.matches(rule("图", 2), "发张图"), "regex search not equality")
    verify(KeywordReplyPolicy.matches(rule("^[图,]{1,3}$,^照片$", 2), "照片"), "multiple expressions")
    verify(KeywordReplyPolicy.matches(rule("^[图,]{1,3}$,^照片$", 2), "图,图"), "class and quantifier commas")
    verify(KeywordReplyPolicy.matches(rule("^(图,图)$", 2), "图,图"), "group commas")
    verify(KeywordReplyPolicy.matches(rule("图\\,图", 2), "图,图"), "escaped comma")
    verify(!KeywordReplyPolicy.matches(rule("[", 2), "图"), "invalid regex fails closed")
    verify(KeywordReplyPolicy.matches(rule("", 3), "任意文字"), "any does not need keyword")
    for (mode in 0..3) {
        verify(!KeywordReplyPolicy.matches(rule("图", mode).put("excludedKeywords", "图"), "图"), "exclusions mode $mode")
        verify(!KeywordReplyPolicy.matches(rule("图", mode).put("enabled", false), "图"), "disabled mode $mode")
    }
    val bounded = rule("图").put("legacyWordBoundary", true)
    for (text in listOf("图", "（图）", "图！", " 图 ", "图。")) verify(KeywordReplyPolicy.matches(bounded, text), "boundary $text")
    verify(!KeywordReplyPolicy.matches(bounded, "发张图"), "boundary rejects embedded")
    verify(KeywordReplyPolicy.matches(rule("图", 1).put("legacyWordBoundary", true), "图"), "boundary does not override equality")
    for (mode in 0..3) {
        var sent = 0
        val engine = KeywordReplyRuleEngine({ 0 }, { 0 }, {}, { throw it })
        try {
            val input = KeywordReplyPolicy.Input("self", "friend", "friend", if (mode == 3) "other" else "图", false, false, false, false, true, "", 720, 0)
            val p = Properties().apply { setProperty("kr_master", "true") }
            val r = rule(if (mode == 2) "^图{1,3}$" else "图", mode).put("id", "rule_$mode")
            verify(engine.submit(p, JSONArray().put(r), input, { "day" }, valid = { true }, send = { _, _ -> sent++; true }) == KeywordReplyRuleEngine.Decision.QUEUED && engine.barrier() && sent == 1, "actual engine mode $mode")
        } finally { engine.close() }
    }
    val source = KeywordReplySettingsModel(KeywordReplyLegacyConfig.convert(Properties()))
    val index = source.addRule(); source.setRuleText(index, "keyword", "图"); source.addStep(index); source.setStepContent(index, 0, "图片\n回复")
    source.setRaw("rai_tts_ws_token", "do-not-export-secret")
    val text = KeywordReplyRuleTransfer.encode(source)
    verify(!text.contains("do-not-export-secret") && !JSONObject(text).has("raw"), "export only rules")
    verify(KeywordReplyRuleTransfer.decode(text).single().getJSONArray("steps").getJSONObject(0).getString("content") == "图片\n回复", "Chinese newline round trip")
    val beforeId = source.rule(0).getString("id")
    verify(KeywordReplyRuleTransfer.append(source, text) == 1 && source.ruleCount() == 2, "append keeps existing")
    verify(source.rule(0).getString("id") == beforeId && source.rule(1).getString("id") != beforeId, "new IDs")
    verify(source.step(1, 0).getString("id").startsWith(source.rule(1).getString("id")), "step IDs rebuilt")
    verify(source.rawString("rai_tts_ws_token") == "do-not-export-secret", "import does not alter credentials")
    verify(KeywordReplyRuleTransfer.decode(KeywordReplyRuleTransfer.encode(source, 1)).size == 1, "single rule export")
    val saved = source.toJson().toString()
    for (bad in listOf("bad", "[]", "{}", text.replace("\"matchType\": 0", "\"matchType\": 9"), text.replace("\"text\"", "\"futureType\""), "x".repeat(KeywordReplyRuleTransfer.MAX_BYTES + 1))) {
        verify(runCatching { KeywordReplyRuleTransfer.append(source, bad) }.isFailure && source.toJson().toString() == saved, "bad import atomic")
    }
    val invalid = JSONArray().put(source.rule(0)).put(JSONObject(source.rule(0).toString()).put("steps", JSONArray().put(JSONObject().put("legacyType", "future").put("content", "bad"))))
    verify(runCatching { KeywordReplyRuleTransfer.append(source, invalid.toString()) }.isFailure && source.toJson().toString() == saved, "invalid second rule no partial import")
    val p = Properties().apply { setProperty("rai_tts_module_online", "true"); setProperty("rai_tts_voice_reply", "false") }
    verify(TextVoiceCloudPolicy.plan("online", p) == null, "online path preserved")
    verify(TextVoiceCloudPolicy.plan("ms", p)?.voice == "zh-CN-XiaoxiaoNeural", "MS independent of reply switches")
    verify(TextVoiceCloudPolicy.plan("ms", p, true)?.voice == "en-US-GuyNeural", "English MS voice")
    for ((engine, key, voiceKey) in listOf(Triple("wusheng", "rai_tts_ws_token", "rai_tts_ws_vid"), Triple("fa", "rai_tts_fa_apikey", "rai_tts_fa_vid"))) {
        verify(runCatching { TextVoiceCloudPolicy.plan(engine, p) }.isFailure, "missing credential $engine")
        p.setProperty(key, "test-key"); p.setProperty(voiceKey, "voice-id")
        val plan = TextVoiceCloudPolicy.plan(engine, p)!!
        verify(plan.token == "test-key" && plan.voice == "voice-id", "engine configuration $engine")
    }
    verify(p.getProperty("rai_tts_voice_reply") == "false" && p.getProperty("rai_tts_module_online") == "true", "input config immutable")
    return count
}
