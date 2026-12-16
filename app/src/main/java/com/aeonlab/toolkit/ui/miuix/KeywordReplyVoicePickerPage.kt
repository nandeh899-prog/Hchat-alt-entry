package com.aeonlab.toolkit.ui.miuix

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aeonlab.toolkit.hooks.items.keywordreply.*
import com.aeonlab.toolkit.hooks.items.textvoice.TextVoiceSettings
import com.aeonlab.toolkit.utils.HLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior

@Composable
internal fun KeywordReplyVoicePickerPage(model: KeywordReplySettingsModel, engine: String,
    onChanged: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val token = model.rawString("rai_tts_ws_token")
    val field = KeywordReplyVoiceCatalog.field(engine)
    var query by remember { mutableStateOf("") }
    var reload by remember { mutableStateOf(0) }
    var voices by remember(engine, token) { mutableStateOf(emptyList<KeywordReplyVoiceCatalog.Voice>()) }
    var loading by remember { mutableStateOf(true) }
    var status by remember { mutableStateOf("正在获取音色") }
    val initialSelection = remember(engine) { model.rawString(field) }
    val scroll = MiuixScrollBehavior()
    DisposableEffect(Unit) { onDispose { KeywordReplyTtsPreview.stop() } }
    LaunchedEffect(engine, token, reload) {
        loading = true
        try {
            val result = withContext(Dispatchers.IO) { runCatching {
                when (engine) {
                    "wusheng" -> KeywordReplyTtsVoices.load(token)
                    "fa" -> KeywordReplyFaVoices.load()
                    "ms" -> KeywordReplyTtsVoices.microsoft()
                    else -> TextVoiceSettings.voiceOptions.map { KeywordReplyVoiceCatalog.Voice(it.key, it.label) }
                }.distinctBy { it.id }
            } }
            result.fold({
                voices = it.sortedWith(compareBy<KeywordReplyVoiceCatalog.Voice> { it.id != initialSelection }
                    .thenBy { engine == "ms" && !it.id.startsWith("zh-") })
                status = if (it.isEmpty()) "暂无可用音色" else "共 ${it.size} 个音色，选择后返回保存配置"
            }, {
                status = "音色获取失败，请检查网络或密钥后重试"
                HLog.e("[AeonLab:KeywordReply] 音色列表加载失败 engine=$engine", it)
            })
        } finally { loading = false }
    }
    val filtered = remember(voices, query) {
        voices.filter { it.name.contains(query, true) || it.id.contains(query, true) }
    }
    PageScaffold(title = "音色选择", largeTitle = "音色选择", scrollBehavior = scroll, onBack = onBack,
        bottomBar = { BottomActionBar("返回", onBack) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection),
            contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 84.dp)) {
            item { SettingsCard {
                InputRow("搜索音色", "按中文名称、语言或 ID 搜索", query) { query = it }
                InsetDivider()
                ActionRow(if (loading) "正在获取音色" else "刷新音色列表", status) { if (!loading) reload++ }
            } }
            items(filtered, key = { it.id }) { voice ->
                SettingsCard {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            ActionRow((if (model.rawString(field) == voice.id) "已选 · " else "") + voice.name, voice.id, showArrow = false) {
                                model.setRaw(field, voice.id)
                                model.setRaw(field + "_label", voice.name)
                                onChanged()
                            }
                        }
                        Box(Modifier.width(88.dp)) {
                            ActionRow("试听", "", showArrow = false) {
                                val config = java.util.Properties().apply {
                                    model.raw.keys().forEach { setProperty(it, model.raw.getString(it)) }
                                    setProperty(field, voice.id)
                                    setProperty("rai_tts_voice_reply", "true")
                                    setProperty("rai_tts_module_online", (engine == "online").toString())
                                    if (engine != "online") setProperty("rai_tts_engine", engine)
                                }
                                KeywordReplyTtsPreview.preview(context, config)
                            }
                        }
                    }
                }
            }
            if (!loading && filtered.isEmpty()) item { SettingsCard { ActionRow("没有匹配的音色", "可修改搜索条件或刷新列表") {} } }
        }
    }
}
