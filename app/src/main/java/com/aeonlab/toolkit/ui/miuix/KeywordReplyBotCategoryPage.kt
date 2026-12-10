package com.aeonlab.toolkit.ui.miuix
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aeonlab.toolkit.hooks.items.keywordreply.KeywordReplySettingsModel
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
@Composable
internal fun KeywordReplyBotCategoryPage(model: KeywordReplySettingsModel, category: String,
    onChanged: () -> Unit, onBack: () -> Unit, onVoices: (String) -> Unit,
    listState: androidx.compose.foundation.lazy.LazyListState) {
    val title = when(category) { "music" -> "点歌设置"; "tts" -> "语音与 TTS"; "vision" -> "识图设置"; else -> "表情设置" }
    val scroll = MiuixScrollBehavior()
    PageScaffold(title = title, largeTitle = title, scrollBehavior = scroll, onBack = onBack,
        bottomBar = { BottomActionBar("返回", onBack) }) { padding ->
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp,
            bottom = padding.calculateBottomPadding() + 84.dp)) {
            item { SettingsCard {
                when(category) {
                    "music" -> {
                        SwitchRow(model.rawBool("rai_enable_music_plugin"), "允许机器人点歌", "按已配置的平台顺序尝试发送") {
                            model.setRawBool("rai_enable_music_plugin", it); onChanged()
                        }
                        if(model.rawBool("rai_enable_music_plugin")) {
                            InsetDivider(); KeywordReplyMusicSettingsRows(model, onChanged)
                            KeywordReplyGirlSettingsRows(model, onChanged)
                        }
                    }
                    "tts" -> KeywordReplyTtsSettingsRows(model, onChanged, onVoices)
                    "vision" -> KeywordReplyVisionSettingsRows(model, onChanged)
                    else -> KeywordReplyEmojiSettingsRows(model, onChanged)
                }
            } }
        }
    }
}
