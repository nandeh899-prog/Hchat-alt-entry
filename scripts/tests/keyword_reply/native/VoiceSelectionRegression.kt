package com.aeonlab.toolkit.hooks.items.keywordreply
import org.json.JSONObject
internal fun runVoiceSelectionRegression(): Int {
    val model = KeywordReplySettingsModel(JSONObject().put("raw", JSONObject()).put("rules", org.json.JSONArray()).put("aiProfiles", JSONObject()))
    val fields = listOf("rai_tts_online_voice", "rai_tts_ws_vid", "rai_tts_fa_vid", "rai_tts_ms_vid")
    for (field in fields) {
        model.setRaw(field, "voice-id")
        model.setRaw(field + "_label", "中文音色")
        val restored = KeywordReplySettingsModel(model.toJson())
        check(restored.rawString(field) == "voice-id")
        check(restored.rawString(field + "_label") == "中文音色")
    }
    check(runCatching { model.setRaw("unknown_key", "x") }.isFailure)
    return fields.size * 2 + 1
}
