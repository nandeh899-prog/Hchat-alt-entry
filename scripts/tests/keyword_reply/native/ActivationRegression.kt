package com.aeonlab.toolkit.hooks.items.keywordreply
import org.json.JSONObject
import java.util.Properties
fun runActivationRegression(): Int {
    var checks = 0
    fun verify(ok: Boolean) { check(ok) { "activation ${checks + 1}" }; checks++ }
    val config = Properties().apply { setProperty("kr_rules", "[{\"id\":\"one\",\"keyword\":\"hello\",\"replyContent\":\"回复\"}]") }
    val snapshot = KeywordReplyLegacyConfig.convert(config)
    verify(KeywordReplyActivation.issues(snapshot).isEmpty())
    snapshot.put("activationReady", true)
    snapshot.getJSONObject("raw").put("kr_bot_enable", "true")
    verify(KeywordReplyActivation.issues(snapshot).any { it.contains("AI 接口") })
    // 单档案但未显式选择文本档案：迁移快照的常见形态，必须自动补选而不是拒绝激活。
    snapshot.put("aiProfiles", JSONObject().put("p", JSONObject().put("apiKey", "k").put("apiUrl", "https://a.example/v1").put("modelName", "m")))
    snapshot.put("textAiProfile", JSONObject.NULL)
    verify(KeywordReplyActivation.textProfileName(snapshot) == "p")
    verify(KeywordReplyActivation.issues(snapshot).isEmpty())
    // 多档案且未选择时不能猜，必须继续报告缺少可用接口。
    snapshot.getJSONObject("aiProfiles").put("q", JSONObject().put("apiKey", "k2").put("apiUrl", "https://b.example/v1").put("modelName", "m2"))
    verify(KeywordReplyActivation.textProfileName(snapshot).isEmpty())
    verify(KeywordReplyActivation.issues(snapshot).any { it.contains("AI 接口") })
    snapshot.getJSONObject("aiProfiles").remove("q")
    snapshot.put("textAiProfile", "p")
    verify(KeywordReplyActivation.issues(snapshot).isEmpty())
    snapshot.getJSONObject("aiProfiles").getJSONObject("p").put("apiKey", "")
    verify(KeywordReplyActivation.issues(snapshot).any { it.contains("AI 接口") })
    snapshot.getJSONObject("aiProfiles").getJSONObject("p").put("apiKey", "k")
    snapshot.getJSONObject("raw").put("rai_vision_enabled", "true")
    verify(KeywordReplyActivation.issues(snapshot).any { it.contains("识图") })
    snapshot.getJSONObject("raw").put("rai_vision_enabled", "false")
    snapshot.getJSONObject("raw").put("kr_bot_enable", "false")
    snapshot.getJSONObject("raw").put("rai_enable_quote_reply", "true")
    verify(KeywordReplyActivation.issues(snapshot).isEmpty())
    val step = snapshot.getJSONArray("rules").getJSONObject(0).getJSONArray("steps").getJSONObject(0)
    step.put("legacyType", "unknown")
    verify(KeywordReplyActivation.issues(snapshot).any { it.contains("未适配") })
    step.put("enabled", false)
    verify(KeywordReplyActivation.issues(snapshot).isEmpty())
    snapshot.put("version", 999)
    verify(KeywordReplyActivation.issues(snapshot).any { it.contains("版本") })
    val empty = KeywordReplyActivation.issues(JSONObject())
    verify(empty.size == 3)
    return checks
}