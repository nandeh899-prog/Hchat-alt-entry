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
    onManageProfiles: () -> Unit,
    onCategory: (String) -> Unit,
    list: androidx.compose.foundation.lazy.LazyListState,
    onSave: () -> Unit, busy: Boolean
) {
    val scroll = MiuixScrollBehavior()
    PageScaffold(title = "机器人设置", largeTitle = "机器人设置", scrollBehavior = scroll,
        onBack = onBack, bottomBar = { BottomActionBar(if (busy) "保存中" else "保存", { if (!busy) onSave() }, secondaryText = "返回", onSecondaryClick = onBack) }) { padding ->
        LazyColumn(modifier = Modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection), state = list,
            contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 84.dp)) {
            item { SmallTitle(text = "AI 机器人") }
            item { SettingsCard {
                SwitchRow(model.rawBool("kr_bot_enable"), "启用机器人", "使用 AI 档案或模块内置小智响应消息") {
                    model.setRawBool("kr_bot_enable", it); onChanged()
                }
                if (model.rawBool("kr_bot_enable")) {
                    InsetDivider()
                    SwitchRow(model.rawBool("rai_use_xiaozhi"), "调用模块内置小智 AI", "复用模块小智的地址、登录态和智能体；无需另配 AI 档案，语音沿用本页 TTS 设置") {
                        model.setRawBool("rai_use_xiaozhi", it); onChanged()
                    }
                    if (!model.rawBool("rai_use_xiaozhi")) {
                        InsetDivider()
                        val names = model.aiProfileNames()
                        if (names.isNotEmpty()) {
                            PopupChoiceRow(title = "文本 AI 档案", summary = names.firstOrNull { it == model.textAiProfile() }?.let { model.aiProfile(it).optString("botName").ifBlank { it } } ?: "请选择文本 AI 档案",
                                options = names.map { PopupChoice(model.aiProfile(it).optString("botName").ifBlank { it }, it) }, currentValue = model.textAiProfile(),
                                onValueChanged = { model.setTextAiProfile(it); onChanged() })
                            InsetDivider()
                        }
                        ActionRow("管理 AI 档案", "设置接口地址、模型及密钥", onManageProfiles)
                    }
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
                    ActionRow("点歌设置", "点歌平台、女声翻唱与发送方式") { onCategory("music") }
                    InsetDivider()
                    ActionRow("语音与 TTS", "合成引擎、密钥、音色与试听") { onCategory("tts") }
                    InsetDivider()
                    ActionRow("识图设置", "视觉模型与图片上下文") { onCategory("vision") }
                    InsetDivider()
                    ActionRow("表情设置", "触发概率与微信表情") { onCategory("emoji") }
                }
            } }
        }
    }
}
