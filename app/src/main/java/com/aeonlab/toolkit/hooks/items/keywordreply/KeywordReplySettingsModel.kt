package com.aeonlab.toolkit.hooks.items.keywordreply

import org.json.JSONArray
import org.json.JSONObject

/**
 * 原生设置页的编辑模型：只做结构增删改与校验，不依赖 Android，便于 JVM 回归。
 * 所有写入都落在快照副本上，保存由 [KeywordReplyConfigStore] 负责修订号与原子提交。
 */
internal class KeywordReplySettingsModel(source: JSONObject) {
    val snapshot: JSONObject = JSONObject(source.toString())
    init {
        // 迁移快照只有一个 AI 档案时，补写明确的文本档案选择；多档案不猜测。
        val selected = KeywordReplyActivation.textProfileName(snapshot)
        if (selected.isNotBlank() && snapshot.isNull("textAiProfile")) {
            snapshot.put("textAiProfile", selected)
        }
    }
    val raw: JSONObject get() = snapshot.getJSONObject("raw")
    val rules: JSONArray get() = snapshot.getJSONArray("rules")

    fun rule(index: Int): JSONObject = rules.getJSONObject(index)

    fun ruleCount(): Int = rules.length()

    fun addRule(): Int {
        val id = nextRuleId()
        rules.put(JSONObject().apply {
            put("id", id)
            put("name", "关键词规则 ${rules.length() + 1}")
            put("enabled", true)
            put("keyword", "")
            put("excludedKeywords", "")
            put("matchType", 0)
            put("legacyWordBoundary", false)
            put("cooldownSeconds", 0L)
            put("cooldownScope", "rule")
            put("selectionPolicy", "random_one")
            put("steps", JSONArray())
        })
        return rules.length() - 1
    }

    fun removeRule(index: Int) {
        check(index in 0 until rules.length()) { "规则序号越界" }
        rules.remove(index)
    }

    fun moveRule(index: Int, delta: Int): Int {
        val target = index + delta
        if (index !in 0 until rules.length() || target !in 0 until rules.length()) return index
        // org.json 的 put(index, value) 是替换而非插入，必须重建数组才能保持条数。
        val items = (0 until rules.length()).map { rules.getJSONObject(it) }
        val reordered = items.toMutableList()
        val item = reordered.removeAt(index)
        reordered.add(target, item)
        while (rules.length() > 0) rules.remove(0)
        reordered.forEach(rules::put)
        return target
    }

    fun addStep(ruleIndex: Int): Int {
        val rule = rule(ruleIndex)
        val steps = rule.getJSONArray("steps")
        val id = nextStepId(rule, steps.length())
        steps.put(JSONObject().apply {
            put("id", id)
            put("enabled", true)
            put("mode", 0)
            put("legacyType", "text")
            put("content", "")
            put("delayMs", 0)
            put("randomDelay", false)
            put("requiresNetwork", false)
        })
        return steps.length() - 1
    }

    fun removeStep(ruleIndex: Int, stepIndex: Int) {
        val steps = rule(ruleIndex).getJSONArray("steps")
        check(stepIndex in 0 until steps.length()) { "回复步骤序号越界" }
        steps.remove(stepIndex)
    }

    fun step(ruleIndex: Int, stepIndex: Int): JSONObject =
        rule(ruleIndex).getJSONArray("steps").getJSONObject(stepIndex)

    fun stepCount(ruleIndex: Int): Int = rule(ruleIndex).getJSONArray("steps").length()

    /** 类型切换必须同步 mode 与 requiresNetwork，避免出现“文本类型却按网络媒体发送”。 */
    fun setStepType(ruleIndex: Int, stepIndex: Int, type: String) {
        check(type in TYPES) { "不支持的回复类型: $type" }
        val step = step(ruleIndex, stepIndex)
        step.put("legacyType", type)
        step.put("mode", MODES[type] ?: -1)
        step.put("requiresNetwork", type in NETWORK_TYPES)
    }

    fun setStepContent(ruleIndex: Int, stepIndex: Int, content: String) {
        step(ruleIndex, stepIndex).put("content", content)
    }

    fun setStepEnabled(ruleIndex: Int, stepIndex: Int, enabled: Boolean) {
        step(ruleIndex, stepIndex).put("enabled", enabled)
    }

    fun setRuleText(ruleIndex: Int, key: String, value: String) {
        check(key in RULE_TEXT_KEYS) { "不支持的规则字段: $key" }
        rule(ruleIndex).put(key, value)
    }

    fun setRuleMatchType(ruleIndex: Int, value: Int) {
        require(value in 0..3)
        rule(ruleIndex).put("matchType", value)
    }
    fun setRuleEnabled(ruleIndex: Int, enabled: Boolean) {
        rule(ruleIndex).put("enabled", enabled)
    }

    fun setRuleWordBoundary(ruleIndex: Int, enabled: Boolean) {
        rule(ruleIndex).put("legacyWordBoundary", enabled)
    }

    fun setRuleCooldown(ruleIndex: Int, seconds: Long) {
        rule(ruleIndex).put("cooldownSeconds", seconds.coerceIn(0L, Long.MAX_VALUE / 1000L))
    }

    fun rawString(key: String, default: String = ""): String = raw.optString(key, default)

    fun rawBool(key: String, default: Boolean = false): Boolean =
        raw.optString(key, if (default) "true" else "false").lowercase() in setOf("true", "on")

    fun setRaw(key: String, value: String) {
        check(key in RAW_KEYS) { "不支持的配置键: $key" }
        raw.put(key, value)
    }

    fun setRawBool(key: String, value: Boolean) = setRaw(key, if (value) "true" else "false")

    fun aiProfileNames(): List<String> {
        val profiles = snapshot.optJSONObject("aiProfiles") ?: return emptyList()
        return profiles.keys().asSequence().sorted().toList()
    }

    fun textAiProfile(): String = KeywordReplyActivation.textProfileName(snapshot)

    fun setTextAiProfile(name: String) {
        check(name in aiProfileNames()) { "AI 档案不存在" }
        snapshot.put("textAiProfile", name)
    }

    fun aiProfile(name: String): JSONObject = snapshot.getJSONObject("aiProfiles").getJSONObject(name)

    fun addAiProfile(): String {
        val profiles = snapshot.getJSONObject("aiProfiles")
        var index = 1
        while (profiles.has("关键词 AI $index")) index++
        val name = "关键词 AI $index"
        profiles.put(name, JSONObject().put("apiKey", "").put("apiUrl", "")
            .put("apiPath", "/chat/completions").put("modelName", "").put("systemPrompt", ""))
        if (textAiProfile().isBlank()) setTextAiProfile(name)
        return name
    }

    fun setAiField(name: String, key: String, value: String) {
        check(key in setOf("apiKey", "apiUrl", "apiPath", "modelName", "systemPrompt", "botName")) { "不支持的 AI 字段" }
        aiProfile(name).put(key, value)
    }

    fun removeAiProfile(name: String) {
        check(name != textAiProfile() && name != snapshot.optString("visionAiProfile")) { "请先解除文本或识图档案绑定" }
        snapshot.getJSONObject("aiProfiles").remove(name)
    }

    fun conversationPrompt(talker: String): String =
        snapshot.optJSONObject("conversationSettings")?.optJSONObject(talker)?.optString("custom_prompt", "") ?: ""

    fun setConversationPrompt(talker: String, prompt: String) {
        if (talker.isBlank()) return
        val settings = snapshot.optJSONObject("conversationSettings") ?: JSONObject().also {
            snapshot.put("conversationSettings", it)
        }
        val entry = settings.optJSONObject(talker) ?: JSONObject()
        if (prompt.isBlank()) {
            entry.remove("custom_prompt")
            if (entry.length() == 0) settings.remove(talker)
            return
        }
        settings.put(talker, entry.put("custom_prompt", prompt))
    }

    fun conversationTalkers(): List<String> =
        snapshot.optJSONObject("conversationSettings")?.keys()?.asSequence()?.sorted()?.toList() ?: emptyList()

    /** 与运行端同一套核对，编辑页提前暴露问题，避免保存后才发现无法激活。 */
    fun issues(): List<String> = KeywordReplyActivation.issues(snapshot)

    fun toJson(): JSONObject = JSONObject(snapshot.toString())

    private fun nextRuleId(): String {
        val used = HashSet<String>()
        for (index in 0 until rules.length()) used.add(rules.getJSONObject(index).optString("id", ""))
        var counter = rules.length() + 1
        while (true) {
            val candidate = "keyword_native_$counter"
            if (used.add(candidate)) return candidate
            counter++
        }
    }

    private fun nextStepId(rule: JSONObject, index: Int): String {
        val base = rule.optString("id", "rule")
        val used = HashSet<String>()
        val steps = rule.getJSONArray("steps")
        for (position in 0 until steps.length()) used.add(steps.getJSONObject(position).optString("id", ""))
        var counter = index + 1
        while (true) {
            val candidate = "${base}_$counter"
            if (used.add(candidate)) return candidate
            counter++
        }
    }

    companion object {
        val TYPES = listOf("text", "image1", "localAudio", "gif", "video", "file", "favorite", "card", "groupCard",
            "netText", "netImage", "netGif", "netVideo", "netAudio")
        val NETWORK_TYPES = setOf("netText", "netImage", "netGif", "netVideo", "netAudio")
        private val MODES = mapOf(
            "text" to 0, "image1" to 1, "localAudio" to 2, "gif" to 4, "video" to 5,
            "card" to 6, "file" to 7, "groupCard" to 8, "favorite" to 13
        )
        private val RULE_TEXT_KEYS = setOf("name", "keyword", "excludedKeywords")
        /** 设置页允许编辑的旧配置键；其余键原样保留，不做隐式改写。 */
        val RAW_KEYS = setOf(
            "rai_tts_online_voice_label", "rai_tts_ws_vid_label", "rai_tts_fa_vid_label", "rai_tts_ms_vid_label", "rai_tts_ws_voice_label",
            "kr_master", "kr_wl_mode", "kr_wl_friends", "kr_wl_groups", "kr_group_at_only",
            "kr_non_friend", "kr_bg_only", "kr_pc_cancel", "kr_time_enable", "kr_time_range",
            "kr_max_enable", "kr_max_daily", "kr_delay_enable", "kr_delay_range",
            "rai_use_xiaozhi", "kr_bot_enable", "rai_random_probability", "rai_context_length", "rai_enable_music_plugin",
            "card_music_commands", "rai_vision_enabled", "rai_tts_voice_reply", "rai_enable_emoji_plugin",
            "rai_enable_quote_reply", "rai_enable_girlfc_plugin", "kr_auto_at", "kr_sign", "kr_sign_enable",
            "rai_bot_custom_name", "rai_context_expire_minutes", "rai_quote_reply_probability",
            // 音乐设置页与语音/识图/表情设置页使用的键，缺一项就会在点选时抛错。
            "voice_music_commands", "music_auto_fallback_enabled",
            "netease_switch", "qq_switch", "kugou_switch", "kuwo_switch", "soda_switch", "migu_switch",
            "multi_netease_enabled", "multi_qq_enabled", "multi_kugou_enabled", "multi_kuwo_enabled",
            "multi_soda_enabled", "multi_migu_enabled",
            "rai_tts_module_online", "rai_tts_online_voice", "rai_tts_engine", "rai_tts_system_voice", "rai_tts_ws_token", "rai_tts_ws_vid", "rai_tts_ws_preset",
            "rai_tts_mf_token", "rai_tts_mf_vid", "rai_tts_fa_apikey", "rai_tts_fa_vid", "rai_tts_ms_vid",
            "rai_vision_api_url", "rai_vision_api_key", "rai_vision_model", "rai_vision_prompt", "rai_vision_keyword",
            "rai_emoji_probability", "rai_emoji_wx_native",
            "rai_voice_priority", "rai_girlfc_trigger", "rai_girlfc_default"
        )
    }
}