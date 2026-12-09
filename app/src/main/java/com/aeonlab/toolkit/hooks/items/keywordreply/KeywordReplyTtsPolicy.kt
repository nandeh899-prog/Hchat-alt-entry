package com.aeonlab.toolkit.hooks.items.keywordreply

import java.util.Properties

/** 语音回复的引擎与凭据解析；不依赖 Android，便于 JVM 回归。 */
internal object KeywordReplyTtsPolicy {
    enum class Engine { SYSTEM, WUSHENG, MOFANG, FA, MS, MODULE_ONLINE }

    data class Plan(val engine: Engine, val voice: String, val token: String, val preset: String)

    fun engine(config: Properties): Engine = when (config.getProperty("rai_tts_engine", "system").trim().lowercase()) {
        "wusheng" -> Engine.WUSHENG
        "mofang" -> Engine.MOFANG
        "fa" -> Engine.FA
        "ms" -> Engine.MS
        else -> Engine.SYSTEM
    }

    /** 开启语音回复但引擎缺少凭据时返回 null，调用方必须回退文本而不是静默失败。 */
    fun plan(config: Properties): Plan? {
        if (!config.getProperty("rai_tts_voice_reply", "false").equals("true", true)) return null
        fun value(key: String) = config.getProperty(key, "").trim()
        if (config.getProperty("rai_tts_module_online", "false").equals("true", true)) {
            val selected = value("rai_tts_online_voice").ifBlank { "1:shigeju" }
            return Plan(Engine.MODULE_ONLINE, selected, "", "")
        }
        val engine = engine(config)
        return when (engine) {
            Engine.SYSTEM -> Plan(engine, value("rai_tts_system_voice"), "", "")
            Engine.WUSHENG -> {
                val token = value("rai_tts_ws_token")
                if (token.isEmpty()) null else Plan(engine, value("rai_tts_ws_vid"), token, value("rai_tts_ws_preset").ifEmpty { "expressive" })
            }
            Engine.MOFANG -> {
                val token = value("rai_tts_mf_token")
                if (token.isEmpty()) null else Plan(engine, value("rai_tts_mf_vid"), token, "")
            }
            Engine.FA -> {
                val key = value("rai_tts_fa_apikey")
                if (key.isEmpty()) null else Plan(engine, value("rai_tts_fa_vid"), key, "")
            }
            Engine.MS -> Plan(engine, value("rai_tts_ms_vid").ifEmpty { "zh-CN-XiaoxiaoNeural" }, "", "")
            Engine.MODULE_ONLINE -> Plan(Engine.MODULE_ONLINE, value("rai_tts_online_voice").ifBlank { "1:shigeju" }, "", "")
        }
    }

    /** 语音正文只保留可朗读内容，避免把标记和换行读出来。 */
    fun speakable(text: String): String = text
        .replace(Regex("\\[AtWx=[^]\\r\\n]*]"), "")
        .replace(Regex("\\[[^]\\r\\n]{0,40}]"), "")
        .replace(Regex("[\\r\\n]+"), "，")
        .replace(Regex("\\s{2,}"), " ")
        .trim()
        .take(600)
}
