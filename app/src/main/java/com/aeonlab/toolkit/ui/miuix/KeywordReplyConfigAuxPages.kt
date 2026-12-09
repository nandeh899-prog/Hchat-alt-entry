package com.aeonlab.toolkit.ui.miuix

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aeonlab.toolkit.hooks.items.keywordreply.KeywordReplySettingsModel
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.SmallTitle

@Composable
internal fun KeywordReplyConfigLoadingPage(status: String, onBack: () -> Unit) {
    val scroll = MiuixScrollBehavior()
    PageScaffold(title = "关键词回复配置", largeTitle = "关键词回复配置", scrollBehavior = scroll,
        onBack = onBack, bottomBar = { BottomActionBar("返回", onBack) }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) { SmallTitle(text = status) }
    }
}

@Composable
internal fun KeywordReplyProfileListPage(
    model: KeywordReplySettingsModel, onOpen: (String) -> Unit, onAdd: () -> Unit, onBack: () -> Unit
) {
    val scroll = MiuixScrollBehavior()
    PageScaffold(title = "AI 档案", largeTitle = "AI 档案", scrollBehavior = scroll, onBack = onBack,
        bottomBar = { BottomActionBar("新增档案", onAdd, secondaryText = "返回", onSecondaryClick = onBack) }) { padding ->
        LazyColumn(contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp,
            bottom = padding.calculateBottomPadding() + 84.dp)) {
            items(model.aiProfileNames().size) { index ->
                val name = model.aiProfileNames()[index]
                SettingsCard { ActionRow(model.aiProfile(name).optString("botName").ifBlank { name }, if (name == model.textAiProfile()) "文本机器人当前使用" else "点击编辑") { onOpen(name) } }
            }
        }
    }
}