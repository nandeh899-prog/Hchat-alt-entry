package com.aeonlab.toolkit.hooks.items.keywordreply

import org.json.JSONObject
import java.util.Properties

fun runAiImportRegression(): Int {
    var checks = 0
    fun verify(ok: Boolean, name: String) { check(ok) { name }; checks++ }
    val source = Properties().apply {
        setProperty("rai_deepseek_api_key", "synthetic-text")
        setProperty("rai_custom_api_url", "https://example.test:9443/custom%2Froute/chat?version=1&mode=x%20y")
        setProperty("rai_custom_model_name", "deepseek-chat")
        setProperty("rai_user_custom_persona", "自定义人设")
        setProperty("rai_context_length", "100")
        setProperty("rai_vision_api_key", "synthetic-vision")
        setProperty("rai_vision_prompt", "识别细节")
    }
    val existing = JSONObject().put("我的配置", JSONObject().put("apiKey", "synthetic-existing"))
    val original = existing.toString()
    val plan = KeywordReplyAiImport.plan(source, existing, "我的配置")
    verify(existing.toString() == original, "import never mutates existing")
    verify(plan.activeName == "我的配置" && plan.profiles.getJSONObject("我的配置").getString("apiKey") == "synthetic-existing", "existing active profile intact")
    verify(plan.textName != null && plan.visionName != null && plan.textName != plan.visionName, "independent named profiles")
    val text = plan.profiles.getJSONObject(plan.textName!!)
    verify(text.getString("apiUrl") + text.getString("apiPath") == source.getProperty("rai_custom_api_url"), "exact escaped path and query retained")
    verify(text.getString("modelName") == "deepseek-chat", "custom model never renamed")
    verify(text.getInt("contextLimit") == 50 && text.getString("systemPrompt") == "自定义人设", "bounded imported context and persona")
    val vision = plan.profiles.getJSONObject(plan.visionName!!)
    verify(vision.getString("apiKey") == "synthetic-vision" && vision.getInt("contextLimit") == 0, "vision credentials and context isolated")
    verify(vision.getString("apiUrl") + vision.getString("apiPath") == "https://open.bigmodel.cn/api/paas/v4/chat/completions", "vision default full path")
    val retry = KeywordReplyAiImport.plan(source, plan.profiles, plan.activeName)
    verify(retry.profiles.length() == 3 && retry.textName == plan.textName && retry.visionName == plan.visionName, "retry idempotent")
    val conflict = JSONObject(existing.toString()).put(plan.textName, JSONObject().put("custom", "保留"))
    val collision = KeywordReplyAiImport.plan(source, conflict, "我的配置")
    verify(collision.textName != plan.textName && collision.profiles.getJSONObject(plan.textName).getString("custom") == "保留", "user named collision preserved")
    source.setProperty("rai_user_custom_persona", "新的人设")
    val changed = KeywordReplyAiImport.plan(source, plan.profiles, "我的配置")
    verify(changed.textName != plan.textName && changed.profiles.has(plan.textName), "changed source keeps prior imported profile")
    val empty = KeywordReplyAiImport.plan(Properties(), existing, "missing-name")
    verify(empty.profiles.length() == 1 && empty.textName == null && empty.visionName == null && empty.activeName == "missing-name", "no credentials no phantom profile")
    for (url in listOf("file:///private/api", "https://example.test", "https://example.test/", "https://example.test/chat#fragment", "https://user:pass@example.test/chat")) {
        source.setProperty("rai_custom_api_url", url)
        verify(runCatching { KeywordReplyAiImport.plan(source, existing, "我的配置") }.isFailure, "invalid endpoint fails without partial write")
        verify(existing.toString() == original, "failed import does not change target")
    }
    return checks
}
