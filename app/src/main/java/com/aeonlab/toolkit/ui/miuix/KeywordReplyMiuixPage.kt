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
    var status by remember { mutableStateOf("") }
    var revision by remember { mutableStateOf(0) }
    var migrationRevision by remember { mutableStateOf(0) }
    var migrationStatus by remember { mutableStateOf("检查旧配置并生成备份，完成后保留当前设置") }
    LaunchedEffect(migrationRevision) {
        if (migrationRevision > 0) {
            busy = true
            try {
                val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { KeywordReplyRuntime.prepareMigration() }
                migrationStatus = result.fold({ preview ->
                    if (preview == null) "尚无旧配置，请先在规则或机器人页面保存配置"
                    else "已备份：${preview.rules} 条规则、${preview.aiProfiles} 个 AI 配置、${preview.issues} 项待适配内容"
                }, { error -> "预检失败：${error.message ?: "未知错误"}" })
            } finally { busy = false }
        }
    }
    LaunchedEffect(revision) {
        if (revision > 0) {
            busy = true
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { KeywordReplyRuntime.reload() }
            val error = result.exceptionOrNull()
            status = error?.message ?: if (enabled) "引擎已启用" else "引擎已关闭"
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
                InsetDivider()
                ActionRow("重新加载引擎", if (busy) "引擎加载中" else status.ifBlank { "启用后自动加载，失败可重试" }) {
                    if (!busy) revision++
                }
                InsetDivider()
                ActionRow("原生迁移预检", if (busy) "正在处理" else migrationStatus) {
                    if (!busy) {
                        busy = true
                        migrationRevision++
                    }
                }
            } }
        }
    }
}
    }
    }
