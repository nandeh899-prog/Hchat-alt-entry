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

/** 编辑草稿由父页面持有；这里只上报修改，持久化统一在用户保存时执行。 */
@Composable
internal fun KeywordReplyRuleEditorPage(
    model: KeywordReplySettingsModel,
    index: Int,
    onChanged: () -> Unit,
    onBack: () -> Unit,
    onOpenStep: (Int) -> Unit,
    onRemove: () -> Unit
) {
    val scroll = MiuixScrollBehavior()
    val listState = rememberLazyListState()
    if (index !in 0 until model.ruleCount()) return
    val rule = model.rule(index)
    PageScaffold(
        title = "编辑关键词规则", largeTitle = "编辑关键词规则", scrollBehavior = scroll,
        onBack = onBack,
        bottomBar = { BottomActionBar("返回", onBack, secondaryText = "删除规则", onSecondaryClick = onRemove) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection), state = listState,
            contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 84.dp)
        ) {
            item { SmallTitle(text = "触发设置") }
            item { SettingsCard {
                SwitchRow(rule.optBoolean("enabled", true), "启用这条规则", "关闭后保留内容") {
                    model.setRuleEnabled(index, it); onChanged()
                }
                InsetDivider()
                InputRow("名称", "便于区分规则", rule.optString("name")) {
                    model.setRuleText(index, "name", it); onChanged()
                }
                InsetDivider()
                InputRow("关键词", "多个关键词用英文逗号分隔", rule.optString("keyword")) {
                    model.setRuleText(index, "keyword", it); onChanged()
                }
                InsetDivider()
                PopupChoiceRow(title = "匹配方式", summary = "全匹配要求消息正文与关键词相同",
                    options = listOf("包含匹配", "全匹配", "正则匹配", "任意消息").mapIndexed { i, label -> PopupChoice(label, i.toString()) },
                    currentValue = rule.optInt("matchType", 0).toString(),
                    onValueChanged = { model.setRuleMatchType(index, it.toInt()); onChanged() })
                InsetDivider()
                InputRow("排除词", "消息正文包含任一排除词就跳过此规则，多个用英文逗号分隔", rule.optString("excludedKeywords")) {
                    model.setRuleText(index, "excludedKeywords", it); onChanged()
                }
                InsetDivider()
                SwitchRow(rule.optBoolean("legacyWordBoundary", false), "按词边界匹配", "关键词两侧须为边界或空白、标点") {
                    model.setRuleWordBoundary(index, it); onChanged()
                }
                InsetDivider()
                InputRow("冷却秒数", "同一规则跨会话共享冷却，0 表示关闭", rule.optLong("cooldownSeconds").toString()) {
                    it.toLongOrNull()?.let { seconds -> model.setRuleCooldown(index, seconds); onChanged() }
                }
            } }
            item { SmallTitle(text = "回复内容") }
            items(model.stepCount(index)) { stepIndex ->
                val step = model.step(index, stepIndex)
                SettingsCard {
                    ActionRow("第 ${stepIndex + 1} 项 · ${step.optString("legacyType")}",
                        step.optString("content").take(100).ifBlank { "尚未设置内容" }) { onOpenStep(stepIndex) }
                }
            }
            item { SettingsCard {
                ActionRow("添加回复内容", "按配置顺序发送") {
                    val added = model.addStep(index); onChanged(); onOpenStep(added)
                }
            } }
        }
    }
}
