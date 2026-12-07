package com.aeonlab.toolkit.ui.miuix

import androidx.compose.runtime.Composable
import com.aeonlab.toolkit.hooks.items.keywordreply.KeywordReplySettingsModel

/** 语音回复：引擎切换后只显示该引擎需要的凭据，避免露出无效输入框。 */
@Composable
internal fun KeywordReplyTtsSettingsRows(model: KeywordReplySettingsModel, onChanged: () -> Unit) {
    SwitchRow(model.rawBool("rai_tts_voice_reply"), "语音回复", "用合成语音代替文本回复，失败自动回退文本") {
        model.setRawBool("rai_tts_voice_reply", it); onChanged()
    }
    if (!model.rawBool("rai_tts_voice_reply")) return
    InsetDivider()
    val engines = listOf("system" to "系统 TTS", "wusheng" to "悟声", "mofang" to "配音魔方",
        "fa" to "轩心云", "ms" to "微软 Edge")
    PopupChoiceRow(title = "合成引擎", summary = "云端引擎需要对应密钥",
        options = engines.map { PopupChoice(it.second, it.first) },
        currentValue = model.rawString("rai_tts_engine", "system"),
        onValueChanged = { model.setRaw("rai_tts_engine", it); onChanged() })
    when (model.rawString("rai_tts_engine", "system")) {
        "wusheng" -> {
            InsetDivider()
            InputRow("悟声密钥", "Bearer Token", model.rawString("rai_tts_ws_token")) {
                model.setRaw("rai_tts_ws_token", it); onChanged()
            }
            InsetDivider()
            InputRow("悟声音色 ID", "留空使用默认音色", model.rawString("rai_tts_ws_vid")) {
                model.setRaw("rai_tts_ws_vid", it); onChanged()
            }
        }
        "mofang" -> {
            InsetDivider()
            InputRow("魔方密钥", "Bearer Token", model.rawString("rai_tts_mf_token")) {
                model.setRaw("rai_tts_mf_token", it); onChanged()
            }
            InsetDivider()
            InputRow("魔方音色 ID", "留空使用默认音色", model.rawString("rai_tts_mf_vid")) {
                model.setRaw("rai_tts_mf_vid", it); onChanged()
            }
        }
        "fa" -> {
            InsetDivider()
            InputRow("轩心云密钥", "API Key", model.rawString("rai_tts_fa_apikey")) {
                model.setRaw("rai_tts_fa_apikey", it); onChanged()
            }
            InsetDivider()
            InputRow("轩心云音色 ID", "留空使用默认音色", model.rawString("rai_tts_fa_vid")) {
                model.setRaw("rai_tts_fa_vid", it); onChanged()
            }
        }
        "ms" -> {
            InsetDivider()
            InputRow("Edge 音色", "例如 zh-CN-XiaoxiaoNeural", model.rawString("rai_tts_ms_vid", "zh-CN-XiaoxiaoNeural")) {
                model.setRaw("rai_tts_ms_vid", it); onChanged()
            }
        }
        else -> {
            InsetDivider()
            InputRow("系统音色", "留空使用系统默认", model.rawString("rai_tts_system_voice")) {
                model.setRaw("rai_tts_system_voice", it); onChanged()
            }
        }
    }
}