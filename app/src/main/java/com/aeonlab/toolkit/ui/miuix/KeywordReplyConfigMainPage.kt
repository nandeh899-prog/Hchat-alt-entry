package com.aeonlab.toolkit.ui.miuix

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.aeonlab.toolkit.hooks.items.keywordreply.KeywordReplySettingsModel
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.SmallTitle

@Composable
internal fun KeywordReplyConfigMainPage(
    model: KeywordReplySettingsModel, listState: LazyListState, status: String, busy: Boolean,
    onChanged: () -> Unit, onSave: () -> Unit, onBack: () -> Unit,
    onRule: (Int) -> Unit, onBot: () -> Unit, onPick: (String) -> Unit, onProfiles: () -> Unit
) {
    val scroll = MiuixScrollBehavior()
    PageScaffold(title = "规则与机器人", largeTitle = "规则与机器人", scrollBehavior = scroll,
        onBack = onBack, bottomBar = {
            BottomActionBar(if (busy) "保存中" else "保存", { if (!busy) onSave() },
                secondaryText = "返回", onSecondaryClick = onBack)
        }) { padding ->
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection),
            contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 84.dp)) {
            item { SmallTitle(text = "权限") }
            item { SettingsCard {
                for ((key, label) in listOf("kr_master" to "允许规则与机器人响应", "kr_group_at_only" to "群聊仅被艾特时响应",
                    "kr_non_friend" to "允许非好友私聊", "kr_bg_only" to "仅微信在后台时响应", "kr_pc_cancel" to "过滤电脑端消息")) {
                    SwitchRow(model.rawBool(key), label, "按当前账号和会话检查") {
                        model.setRawBool(key, it); onChanged()
                    }
                    InsetDivider()
                }
                PopupChoiceRow(title = "名单模式", summary = "名单为空时不限制",
                    options = listOf(PopupChoice("仅名单内", "include"), PopupChoice("排除名单内", "exclude")),
                    currentValue = model.rawString("kr_wl_mode", "include"),
                    onValueChanged = { model.setRaw("kr_wl_mode", it); onChanged() })
                ActionRow("好友名单", "通过好友与标签选择器管理") { onPick("kr_wl_friends") }
                ActionRow("群聊名单", "通过群聊选择器管理") { onPick("kr_wl_groups") }
            } }
            item { SmallTitle(text = "时间与频率") }
            item { SettingsCard {
                for ((key, label, field) in listOf(Triple("kr_time_enable", "限定时间段", "kr_time_range"),
                    Triple("kr_max_enable", "每日回复上限", "kr_max_daily"),
                    Triple("kr_delay_enable", "随机回复延迟", "kr_delay_range"))) {
                    SwitchRow(model.rawBool(key), label, "开启后设置具体范围") {
                        model.setRawBool(key, it); onChanged()
                    }
                    if (model.rawBool(key)) {
                        val hint = when (field) {
                            "kr_time_range" -> "如 09:00-22:00，可跨午夜"
                            "kr_max_daily" -> "按账号和日期计数，0 不限制"
                            else -> "毫秒，如 500-2000"
                        }
                        InputRow(label, hint, model.rawString(field)) { model.setRaw(field, it); onChanged() }
                    }
                    InsetDivider()
                }
                SwitchRow(model.rawBool("kr_sign_enable"), "追加签名", "仅影响规则文本回复") {
                    model.setRawBool("kr_sign_enable", it); onChanged()
                }
                if (model.rawBool("kr_sign_enable")) InputRow("签名", "保留换行", model.rawString("kr_sign")) {
                    model.setRaw("kr_sign", it); onChanged()
                }
                SwitchRow(model.rawBool("kr_auto_at"), "回复时艾特发送者", "群聊规则回复使用") {
                    model.setRawBool("kr_auto_at", it); onChanged()
                }
            } }
            item { SmallTitle(text = "规则（${model.ruleCount()}）") }
            items(model.ruleCount(), key = { model.rule(it).getString("id") }) { index ->
                val rule = model.rule(index)
                SettingsCard { ActionRow(rule.optString("name"), listOf(rule.optString("keyword").ifBlank { "未设置关键词" },
                    listOf("包含匹配", "全匹配", "正则匹配", "任意消息").getOrElse(rule.optInt("matchType", 0)) { "包含匹配" },
                    "冷却 ${rule.optLong("cooldownSeconds")} 秒", if (rule.optBoolean("enabled", true)) "已启用" else "已停用").joinToString(" · ")) { onRule(index) } }
            }
            item { SettingsCard { ActionRow("新增规则", "新增独立规则及回复步骤") {
                val index = model.addRule(); onChanged(); onRule(index)
            } } }
            item { SmallTitle(text = "机器人") }
            item { SettingsCard { ActionRow("机器人设置", "触发方式、上下文、点歌、识图与语音", onBot) } }
            item { SettingsCard { ActionRow("AI 档案", "管理模型接口、密钥与连通测试", onProfiles) } }
            if (status.isNotBlank()) item { SmallTitle(text = status) }
            val issues = model.issues()
            if (issues.isNotEmpty()) item { SmallTitle(text = issues.joinToString("\n")) }
        }
    }
}