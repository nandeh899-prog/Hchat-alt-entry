package com.aeonlab.toolkit.ui.miuix

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.aeonlab.toolkit.hooks.items.keywordreply.KeywordReplySettingsModel
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.SmallTitle

/** 机器人配置草稿，不在输入回调中发起 IO；父页面统一保存和重新加载。 */
@Composable
internal fun KeywordReplyBotEditorPage(
    model: KeywordReplySettingsModel,
    onChanged: () -> Unit,
    onBack: () -> Unit,
    onManageProfiles: () -> Unit
) {
    val scroll = MiuixScrollBehavior()
    val list = rememberLazyListState()
    PageScaffold(title = "机器人设置", largeTitle = "机器人设置", scrollBehavior = scroll,
        onBack = onBack, bottomBar = { BottomActionBar("返回", onBack) }) { padding ->
        LazyColumn(modifier = Modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection), state = list,
            contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 84.dp)) {
            item { SmallTitle(text = "AI 机器人") }
            item { SettingsCard {
                SwitchRow(model.rawBool("kr_bot_enable"), "启用机器人", "使用所选 AI 档案响应消息") {
                    model.setRawBool("kr_bot_enable", it); onChanged()
                }
                if (model.rawBool("kr_bot_enable")) {
                    InsetDivider()
                    val names = model.aiProfileNames()
                    if (names.isNotEmpty()) {
                        PopupChoiceRow(title = "文本 AI 档案", summary = "快捷提问与群聊共用此接口配置",
                            options = names.map { PopupChoice(it, it) }, currentValue = model.textAiProfile(),
                            onValueChanged = { model.setTextAiProfile(it); onChanged() })
                        InsetDivider()
                    }
                    ActionRow("管理 AI 档案", "设置接口地址、模型及密钥", onManageProfiles)
                    InsetDivider()
                    SwitchRow(model.rawBool("rai_enable_quote_reply"), "引用回复", "普通机器人回复按概率引用原消息，快捷提问保持文本") {
                        model.setRawBool("rai_enable_quote_reply", it); onChanged()
                    }
                    if (model.rawBool("rai_enable_quote_reply")) {
                        InputRow("引用概率", "0 至 100", model.rawString("rai_quote_reply_probability", "50")) {
                            model.setRaw("rai_quote_reply_probability", it); onChanged()
                        }
                    }
                    InsetDivider()
                    InputRow("随机插话概率", "沿用旧配置数值", model.rawString("rai_random_probability", "0")) {
                        model.setRaw("rai_random_probability", it); onChanged()
                    }
                    InsetDivider()
                    InputRow("上下文长度", "保留的上下文消息数量", model.rawString("rai_context_length", "20")) {
                        model.setRaw("rai_context_length", it); onChanged()
                    }
                    InsetDivider()
                    SwitchRow(model.rawBool("rai_enable_music_plugin"), "允许机器人点歌", "按已配置的平台顺序尝试发送") {
                        model.setRawBool("rai_enable_music_plugin", it); onChanged()
                    }
                    if (model.rawBool("rai_enable_music_plugin")) {
                        InsetDivider()
                        KeywordReplyMusicSettingsRows(model, onChanged)
                    }
                    InsetDivider()
                    KeywordReplyTtsSettingsRows(model, onChanged)
                    InsetDivider()
                    KeywordReplyVisionSettingsRows(model, onChanged)
                }
            } }
        }
    }
}
