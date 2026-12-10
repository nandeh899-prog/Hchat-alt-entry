package com.aeonlab.toolkit.hooks.items.keywordreply

import org.json.JSONObject

/** 激活前完整性核对：结构、类型与尚未原生适配的能力都必须显式通过，不能靠人工改写标记绕过。 */
internal object KeywordReplyActivation {
    private val types = setOf("text", "image1", "localAudio", "gif", "video", "file", "favorite", "card", "groupCard",
        "netText", "netImage", "netGif", "netVideo", "netAudio")

    /** 旧插件存在、原生运行端尚未接线的能力；开启时拒绝激活，避免静默降级。 */
    private val unsupported = emptyList<Pair<String, String>>()

    /**
     * 返回文本机器人实际使用的档案。旧快照可能只有一个 AI 档案但没有
     * textAiProfile（或保存成 JSONObject.NULL）；单档案时可安全补选，
     * 多档案仍必须由用户明确选择，避免猜错接口。
     */
    fun textProfileName(snapshot: JSONObject): String {
        val selected = if (snapshot.isNull("textAiProfile")) ""
        else snapshot.optString("textAiProfile", "").takeUnless { it == "null" }.orEmpty()
        if (selected.isNotBlank()) return selected
        val profiles = snapshot.optJSONObject("aiProfiles") ?: return ""
        val names = profiles.keys().asSequence().toList()
        return if (names.size == 1) names.single() else ""
    }

    fun issues(snapshot: JSONObject): List<String> {
        val result = ArrayList<String>()
        if (snapshot.optInt("version", 0) != KeywordReplyLegacyConfig.VERSION) result += "配置版本不受支持"
        // 缺失项逐条报告，便于用户一次看到全部问题，而不是修一个再暴露下一个。
        val raw = snapshot.optJSONObject("raw")
        val rules = snapshot.optJSONArray("rules")
        if (raw == null) result += "缺少原始配置"
        if (rules == null) result += "缺少规则列表"
        if (raw == null || rules == null) return result
        // 识图与语音回复依赖机器人链路，单独开启但没有机器人时不会生效。
        if (raw.optString("rai_vision_enabled", "false").equals("true", true) &&
            !raw.optString("kr_bot_enable", "false").equals("true", true)) {
            result += "识图需要先开启机器人"
        }
        if (raw.optString("rai_tts_voice_reply", "false").equals("true", true) &&
            !raw.optString("kr_bot_enable", "false").equals("true", true)) {
            result += "语音回复需要先开启机器人"
        }
        if (raw.optString("rai_vision_enabled", "false").equals("true", true) &&
            raw.optString("rai_vision_api_key", "").isBlank()) {
            result += "识图已开启但缺少 API Key"
        }
        if (raw.optString("kr_bot_enable", "false").equals("true", true) &&
            !raw.optString("rai_use_xiaozhi", "false").equals("true", true)) {
            // 机器人已原生实现，但缺少可用 AI 档案时不能静默变成“只回规则”。
            val name = textProfileName(snapshot)
            val profile = snapshot.optJSONObject("aiProfiles")?.optJSONObject(name)
            if (profile == null || profile.optString("apiKey", "").isBlank() ||
                profile.optString("apiUrl", "").isBlank() || profile.optString("modelName", "").isBlank()) {
                result += "机器人已开启但缺少可用的 AI 接口配置"
            }
        }
        for ((key, name) in unsupported) {
            if (raw.optString(key, "false").equals("true", true)) result += "$name 尚未原生适配，请先在旧设置中关闭"
        }
        val ids = HashSet<String>()
        for (index in 0 until rules.length()) {
            val rule = rules.optJSONObject(index) ?: continue
            val id = rule.optString("id", "")
            if (id.isBlank()) result += "第 ${index + 1} 条规则缺少标识"
            else if (!ids.add(id)) result += "规则标识重复: $id"
            val steps = rule.optJSONArray("steps") ?: continue
            for (stepIndex in 0 until steps.length()) {
                val step = steps.optJSONObject(stepIndex) ?: continue
                if (!step.optBoolean("enabled", true)) continue
                val type = step.optString("legacyType", "")
                if (type !in types) result += "规则 $id 的第 ${stepIndex + 1} 项类型未适配: $type"
            }
        }
        return result
    }
}