package com.aeonlab.toolkit.ui.miuix

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.aeonlab.toolkit.hooks.items.keywordreply.*

@Composable
internal fun TextVoiceCloudSettingsRows(model: KeywordReplySettingsModel, engine: String, onChanged: () -> Unit, onVoices: () -> Unit, purpose: String = "文本转语音") {
    DisposableEffect(Unit) { onDispose { KeywordReplyTtsPreview.stop() } }
    val key = when (engine) { "wusheng" -> "rai_tts_ws_token"; "fa" -> "rai_tts_fa_apikey"; else -> "" }
    if (key.isNotEmpty()) {
        InputRow(if (engine == "wusheng") "悟声密钥" else "轩心云密钥", "仅用于$purpose", model.rawString(key)) {
            model.setRaw(key, it); onChanged()
        }
        InsetDivider()
    }
    val field = KeywordReplyVoiceCatalog.field(engine)
    val selected = model.rawString(field, if (engine == "ms") "zh-CN-XiaoxiaoNeural" else "")
    ActionRow("选择音色", model.rawString(field + "_label").ifBlank { selected.ifBlank { "请选择音色" } }, onVoices)
    InsetDivider()
    InputRow("音色 ID", "可手动填写，也可从列表选择并试听", selected) {
        model.setRaw(field, it); model.setRaw(field + "_label", ""); onChanged()
    }
    val context = LocalContext.current
    ActionRow("试听当前音色", "语速跟随引擎默认") {
        val config = java.util.Properties().apply {
            model.raw.keys().forEach { setProperty(it, model.raw.getString(it)) }
            setProperty("rai_tts_voice_reply", "true"); setProperty("rai_tts_module_online", "false"); setProperty("rai_tts_engine", engine)
        }
        KeywordReplyTtsPreview.preview(context, config)
    }
}
