package com.aeonlab.toolkit.ui.miuix
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.aeonlab.toolkit.hooks.items.keywordreply.*
import com.aeonlab.toolkit.hooks.items.textvoice.TextVoiceSettings

@Composable
internal fun KeywordReplyTtsSettingsRows(model: KeywordReplySettingsModel, onChanged: () -> Unit,
    onVoices: (String) -> Unit) {
    DisposableEffect(Unit) { onDispose { KeywordReplyTtsPreview.stop() } }
    SwitchRow(model.rawBool("rai_tts_voice_reply"), "语音回复", "用合成语音代替文本回复，失败自动回退文本") {
        model.setRawBool("rai_tts_voice_reply", it); onChanged()
    }
    if (!model.rawBool("rai_tts_voice_reply")) return
    InsetDivider()
    SwitchRow(model.rawBool("rai_tts_module_online"), "使用模块在线 TTS", "使用模块在线音色；关闭后使用下方引擎") {
        model.setRawBool("rai_tts_module_online", it); onChanged()
    }
    val online = model.rawBool("rai_tts_module_online")
    val engine = if (online) "online" else model.rawString("rai_tts_engine", "system")
    if (!online) {
        InsetDivider()
        val engines = listOf("system" to "系统 TTS", "wusheng" to "悟声", "fa" to "轩心云", "ms" to "微软 Edge")
        PopupChoiceRow(title = "合成引擎", summary = "悟声与轩心云需要对应密钥",
            options = engines.map { PopupChoice(it.second, it.first) },
            currentValue = engine.takeIf { selected -> engines.any { it.first == selected } } ?: "system",
            onValueChanged = { KeywordReplyTtsPreview.stop(); model.setRaw("rai_tts_engine", it); onChanged() })
    }
    when (engine) {
        "wusheng" -> {
            InsetDivider()
            InputRow("悟声密钥", "Bearer Token", model.rawString("rai_tts_ws_token")) {
                model.setRaw("rai_tts_ws_token", it); onChanged()
            }
        }
        "fa" -> {
            InsetDivider()
            InputRow("轩心云密钥", "API Key", model.rawString("rai_tts_fa_apikey")) {
                model.setRaw("rai_tts_fa_apikey", it); onChanged()
            }
        }
    }
    if (engine in listOf("online", "wusheng", "fa", "ms")) {
        val field = KeywordReplyVoiceCatalog.field(engine)
        val current = model.rawString(field, if (engine == "ms") "zh-CN-XiaoxiaoNeural" else if (online) TextVoiceSettings.DEFAULT_VOICE else "")
        val label = model.rawString(field + "_label").ifBlank {
            if (online) TextVoiceSettings.voiceOptions.firstOrNull { it.key == current }?.label.orEmpty() else ""
        }.ifBlank { current.ifBlank { "请选择音色" } }
        InsetDivider()
        ActionRow("选择音色", label) { onVoices(engine) }
        if (!online) {
            InsetDivider()
            InputRow("音色 ID", "支持手动填写；也可在音色列表选择并试听", current) {
                model.setRaw(field, it); model.setRaw(field + "_label", ""); onChanged()
            }
        }
    } else {
        InsetDivider()
        InputRow("系统音色", "留空使用系统默认", model.rawString("rai_tts_system_voice")) {
            model.setRaw("rai_tts_system_voice", it); onChanged()
        }
    }
    val context = LocalContext.current
    InsetDivider()
    ActionRow("试听当前音色", "生成并播放：你好，这是音色试听") {
        val config = java.util.Properties().apply { model.raw.keys().forEach { setProperty(it, model.raw.getString(it)) } }
        KeywordReplyTtsPreview.preview(context, config)
    }
}
