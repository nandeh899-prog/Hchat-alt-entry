package com.aeonlab.toolkit.ui.miuix

import androidx.compose.runtime.Composable
import com.aeonlab.toolkit.hooks.items.keywordreply.KeywordReplySettingsModel

/** 与运行端同名字段；关闭点歌时由父页整体隐藏。 */
@Composable
internal fun KeywordReplyMusicSettingsRows(model: KeywordReplySettingsModel, onChanged: () -> Unit) {
    InputRow("卡片点歌指令", "多个指令用逗号分隔", model.rawString("card_music_commands", "点歌")) {
        model.setRaw("card_music_commands", it); onChanged()
    }
    InsetDivider()
    InputRow("语音点歌指令", "多个指令用逗号分隔", model.rawString("voice_music_commands", "语音点歌")) {
        model.setRaw("voice_music_commands", it); onChanged()
    }
    InsetDivider()
    InfoRow("统一音源设置", "前往娱乐 → 点歌：平台启停、优先级和接口统一管理，支持新建音乐源")
}
