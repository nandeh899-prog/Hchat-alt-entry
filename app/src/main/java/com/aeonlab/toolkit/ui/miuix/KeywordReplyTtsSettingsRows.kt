package com.aeonlab.toolkit.ui.miuix

import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.platform.LocalContext
import com.aeonlab.toolkit.hooks.items.keywordreply.KeywordReplySettingsModel

/** 语音回复：引擎切换后只显示该引擎需要的凭据，避免露出无效输入框。 */
@Composable
internal fun KeywordReplyTtsSettingsRows(model: KeywordReplySettingsModel, onChanged: () -> Unit) {
    SwitchRow(model.rawBool("rai_tts_voice_reply"), "语音回复", "用合成语音代替文本回复，失败自动回退文本") {
        model.setRawBool("rai_tts_voice_reply", it); onChanged()
    }
    if (!model.rawBool("rai_tts_voice_reply")) return
    InsetDivider()
    SwitchRow(model.rawBool("rai_tts_module_online"), "使用模块在线 TTS", "使用文本转语音功能的在线音色生成关键词语音；关闭后使用下方引擎") {
        model.setRawBool("rai_tts_module_online", it); onChanged()
    }
    if (model.rawBool("rai_tts_module_online")) {
        val context = LocalContext.current
        val voices = com.aeonlab.toolkit.hooks.items.textvoice.TextVoiceSettings.voiceOptions
        val current = model.rawString("rai_tts_online_voice", com.aeonlab.toolkit.hooks.items.textvoice.TextVoiceSettings.DEFAULT_VOICE)
        InsetDivider()
        PopupChoiceRow(title = "在线音色", summary = voices.firstOrNull { it.key == current }?.label ?: "选择音色",
            options = voices.map { PopupChoice(it.label, it.key) }, currentValue = current,
            onValueChanged = { model.setRaw("rai_tts_online_voice", it); onChanged() })
        InsetDivider()
        ActionRow("试听当前音色", "生成并播放：你好，这是音色试听") {
            com.aeonlab.toolkit.hooks.items.keywordreply.KeywordReplyTtsPreview.preview(context, model.rawString("rai_tts_online_voice", com.aeonlab.toolkit.hooks.items.textvoice.TextVoiceSettings.DEFAULT_VOICE))
        }
        return
    }
    InsetDivider()
    val engines = listOf("system" to "系统 TTS", "wusheng" to "悟声",
        "fa" to "轩心云", "ms" to "微软 Edge")
    PopupChoiceRow(title = "合成引擎", summary = "云端引擎需要对应密钥",
        options = engines.map { PopupChoice(it.second, it.first) },
        currentValue = model.rawString("rai_tts_engine", "system").takeIf { selected -> engines.any { it.first == selected } } ?: "system",
        onValueChanged = { model.setRaw("rai_tts_engine", it); onChanged() })
    when (model.rawString("rai_tts_engine", "system")) {
        "wusheng" -> {
            InsetDivider()
            InputRow("悟声密钥", "Bearer Token", model.rawString("rai_tts_ws_token")) {
                model.setRaw("rai_tts_ws_token", it); onChanged()
            }
            val token = model.rawString("rai_tts_ws_token")
            val scope = rememberCoroutineScope()
            var voices by remember(token) { mutableStateOf(emptyList<com.aeonlab.toolkit.hooks.items.keywordreply.KeywordReplyTtsVoices.Voice>()) }
            var loading by remember(token) { mutableStateOf(false) }
            var voiceStatus by remember(token) { mutableStateOf("从当前账号获取可用音色") }
            InsetDivider()
            ActionRow(if (loading) "正在获取音色" else "获取悟声音色列表", voiceStatus) {
                if (!loading) {
                    loading = true
                    scope.launch {
                        try {
                            val result = withContext(Dispatchers.IO) {
                                runCatching { com.aeonlab.toolkit.hooks.items.keywordreply.KeywordReplyTtsVoices.load(token) }
                            }
                            result.fold({ voices = it; voiceStatus = if (it.isEmpty()) "账号暂无可用音色，请先在悟声创建或添加角色" else "已获取 ${it.size} 个音色，请在下方选择" },
                                { error -> voiceStatus = error.message ?: "获取音色失败"; com.aeonlab.toolkit.utils.HLog.e("[AeonLab:KeywordReply] 获取悟声音色失败", error) })
                        } finally { loading = false }
                    }
                }
            }
            if (voices.isNotEmpty()) {
                InsetDivider()
                PopupChoiceRow(title = "悟声音色", summary = voices.firstOrNull { it.id == model.rawString("rai_tts_ws_vid") }?.name ?: model.rawString("rai_tts_ws_voice_label", "请选择音色"),
                    options = voices.map { PopupChoice(it.name, it.id) }, currentValue = model.rawString("rai_tts_ws_vid"),
                    onValueChanged = { selected -> model.setRaw("rai_tts_ws_vid", selected); model.setRaw("rai_tts_ws_voice_label", voices.firstOrNull { it.id == selected }?.name.orEmpty()); onChanged() })
            }
            InsetDivider()
            InputRow("悟声音色 ID", "选择列表音色或填写有效合成 ID", model.rawString("rai_tts_ws_vid")) {
                model.setRaw("rai_tts_ws_vid", it); onChanged()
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
    InsetDivider()
    val previewContext = LocalContext.current
    ActionRow("试听当前引擎音色", "使用上方密钥和音色合成，失败时提示原因") {
        val config = java.util.Properties().apply {
            val raw = model.raw
            raw.keys().forEach { setProperty(it, raw.getString(it)) }
        }
        com.aeonlab.toolkit.hooks.items.keywordreply.KeywordReplyTtsPreview.preview(previewContext, config)
    }
}