package com.aeonlab.toolkit.ui.miuix
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.aeonlab.toolkit.hooks.items.keywordreply.KeywordReplyRuntime
import com.aeonlab.toolkit.preferences.AeonLabStorage
import com.aeonlab.toolkit.ui.FeatureSettingsProvider
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.SmallTitle
@Composable
internal fun KeywordReplyMiuixPage(context: Context, provider: FeatureSettingsProvider, onBack: () -> Unit) {
    var showEditor by remember { mutableStateOf(false) }
    var botEntry by remember { mutableStateOf(false) }
    val sp = remember { AeonLabStorage.preferences(context, KeywordReplyRuntime.PREFS) }
    var enabled by remember { mutableStateOf(sp.getBoolean(KeywordReplyRuntime.ENABLE, false)) }
    var busy by remember { mutableStateOf(false) }
    var revision by remember { mutableStateOf(0) }
    LaunchedEffect(revision) {
        if (revision > 0) {
            busy = true
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { KeywordReplyRuntime.reload() }
            val error = result.exceptionOrNull()
            busy = false
            if (error != null) {
                Toast.makeText(context, "加载失败：" + (error.message ?: "未知错误"), Toast.LENGTH_LONG).show()
            }
        }
    }
    SettingsRouteTransition(showEditor, label = "KeywordReplyEditor", depthOf = { if (it) 1 else 0 }) { editing ->
    if (editing) {
        KeywordReplyNativeSettingsPage(context, startWithBot = botEntry, onBack = { showEditor = false }, onSaved = {
            // 配置保存后立即重载，避免用户必须重启微信才能让新 AI/规则生效。
            if (enabled) revision++
        })
    } else {
    val scrollBehavior = MiuixScrollBehavior()
    PageScaffold(title = provider.title(), largeTitle = provider.title(), scrollBehavior = scrollBehavior,
        bottomBar = { BottomActionBar("返回", onBack) }) { padding ->
        LazyColumn(modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 84.dp)) {
            item { SmallTitle(text = "关键词回复") }
            item { SettingsCard {
                SwitchRow(enabled, "启用关键词回复", "独立于脚本插件总开关，默认关闭") {
                    if (!busy) {
                        enabled = it
                        sp.edit().putBoolean(KeywordReplyRuntime.ENABLE, it).apply()
                        revision++
                    }
                }
                if (enabled) {
                    InsetDivider()
                    ActionRow("规则", "规则、权限与回复内容") {
                        if (!busy) { botEntry = false; showEditor = true }
                    }
                    InsetDivider()
                    ActionRow("机器人", "AI 档案、上下文、点歌、识图与语音") {
                        if (!busy) { botEntry = true; showEditor = true }
                    }
                }
            } }
        }
    }
}
    }
    }
