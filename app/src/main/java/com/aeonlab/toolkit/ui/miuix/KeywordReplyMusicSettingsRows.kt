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
    PopupChoiceRow(title = "语音点歌优先级", summary = "语音失败后回退 QQ 音乐卡片",
        options = listOf(PopupChoice("QQ → 酷我 → 女声", "1"), PopupChoice("酷我 → QQ → 女声", "2"),
            PopupChoice("女声 → QQ → 酷我", "3")), currentValue = model.rawString("rai_voice_priority", "1"),
        onValueChanged = { model.setRaw("rai_voice_priority", it); onChanged() })
    InsetDivider()
    SwitchRow(model.rawBool("music_auto_fallback_enabled", true), "平台失败后自动回退", "成功发送后立即结束，不重复发送") {
        model.setRawBool("music_auto_fallback_enabled", it); onChanged()
    }
    for ((source, title) in listOf("netease" to "网易云", "qq" to "QQ 音乐", "kugou" to "酷狗",
        "kuwo" to "酷我", "soda" to "汽水", "migu" to "咪咕")) {
        InsetDivider()
        SwitchRow(model.rawBool("${source}_switch", true), "允许$title 点歌", "接受该平台的独立点歌指令") {
            model.setRawBool("${source}_switch", it); onChanged()
        }
        if (model.rawBool("${source}_switch", true)) {
            SwitchRow(model.rawBool("multi_${source}_enabled", source == "netease"), "优先尝试$title", "通用点歌按平台顺序尝试已选项") {
                model.setRawBool("multi_${source}_enabled", it); onChanged()
            }
        }
    }
}