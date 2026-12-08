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

private val keywordReplyStepLabels = listOf(
    "text" to "文本", "image1" to "图片", "localAudio" to "语音", "gif" to "表情",
    "video" to "视频", "file" to "文件", "favorite" to "收藏", "card" to "联系人名片",
    "groupCard" to "邀请入群", "netText" to "网络文本", "netImage" to "网络图片",
    "netGif" to "网络表情", "netVideo" to "网络视频", "netAudio" to "网络语音"
)

/** 选择本地媒体、联系人、群聊及收藏交给父路由的现有选择器，避免手填路径和 ID。 */
@Composable
internal fun KeywordReplyStepEditorPage(
    model: KeywordReplySettingsModel,
    ruleIndex: Int,
    stepIndex: Int,
    onChanged: () -> Unit,
    onBack: () -> Unit,
    onRemove: () -> Unit,
    onPickContent: (String) -> Unit
) {
    val scroll = MiuixScrollBehavior()
    val list = rememberLazyListState()
    if (ruleIndex !in 0 until model.ruleCount() || stepIndex !in 0 until model.stepCount(ruleIndex)) return
    val step = model.step(ruleIndex, stepIndex)
    val type = step.optString("legacyType", "text")
    val content = step.optString("content")
    PageScaffold(title = "编辑回复内容", largeTitle = "编辑回复内容", scrollBehavior = scroll,
        onBack = onBack,
        bottomBar = { BottomActionBar("返回", onBack, secondaryText = "删除内容", onSecondaryClick = onRemove) }) { padding ->
        LazyColumn(modifier = Modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection), state = list,
            contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 84.dp)) {
            item { SmallTitle(text = "回复步骤") }
            item { SettingsCard {
                SwitchRow(step.optBoolean("enabled", true), "启用此项内容", "停用时保留配置") {
                    model.setStepEnabled(ruleIndex, stepIndex, it); onChanged()
                }
                InsetDivider()
                PopupChoiceRow(title = "回复类型", summary = "本地媒体通过系统文件选择器选择",
                    options = keywordReplyStepLabels.map { (value, label) -> PopupChoice(label, value) },
                    currentValue = type, onValueChanged = {
                        model.setStepType(ruleIndex, stepIndex, it); onChanged()
                    })
                InsetDivider()
                if (type == "text" || (type in KeywordReplySettingsModel.NETWORK_TYPES && type != "netGif")) {
                    InputRow(if (type == "text") "文本内容" else "请求地址",
                        if (type == "text") "按当前规则发送" else "填写完整 HTTP 或 HTTPS 地址",
                        content, minLines = if (type == "text") 3 else 1) {
                        model.setStepContent(ruleIndex, stepIndex, it); onChanged()
                    }
                } else {
                    val label = when (type) {
                        "card" -> "选择联系人"
                        "groupCard" -> "选择群聊"
                        "favorite" -> "选择收藏"
                        "netGif" -> "搜索并选择网络表情"
                        else -> "选择文件"
                    }
                    ActionRow(label, if (content.isBlank()) "尚未选择" else "已配置，点击重新选择") {
                        onPickContent(type)
                    }
                }
            } }
        }
    }
}