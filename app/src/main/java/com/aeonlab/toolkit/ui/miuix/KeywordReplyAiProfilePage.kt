package com.aeonlab.toolkit.ui.miuix

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Text
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.aeonlab.toolkit.hooks.items.keywordreply.KeywordReplySettingsModel
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun KeywordReplyAiProfilePage(
    model: KeywordReplySettingsModel, name: String,
    onChanged: () -> Unit, onBack: () -> Unit, onRemove: () -> Unit
) {
    val scroll = MiuixScrollBehavior()
    val profile = model.aiProfile(name)
    val scope = rememberCoroutineScope()
    var loadingModels by remember(name) { mutableStateOf(false) }
    var availableModels by remember(name) { mutableStateOf(emptyList<String>()) }
    var modelFilter by remember(name) { mutableStateOf("") }
    var modelsResult by remember(name) { mutableStateOf("填写地址与密钥后可拉取，仍支持手动填写") }
    var testing by remember(name) { mutableStateOf(false) }
    var testResult by remember(name) { mutableStateOf("测试当前草稿模型的流式和非流式请求") }
    PageScaffold(title = name, largeTitle = name, scrollBehavior = scroll, onBack = onBack,
        bottomBar = { BottomActionBar("返回", onBack, secondaryText = "删除档案", onSecondaryClick = onRemove) }) { padding ->
        LazyColumn(modifier = Modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection),
            contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 84.dp)) {
            item { SmallTitle(text = "OpenAI 兼容接口") }
            item { SettingsCard {
                InputRow("档案名称", "仅用于档案列表显示；留空显示原名称", profile.optString("botName")) {
                    model.setAiField(name, "botName", it); onChanged()
                }
                InsetDivider()
                InputRow("接口地址", "支持服务根地址、/v1 地址或完整 chat/completions 地址", profile.optString("apiUrl")) {
                    model.setAiField(name, "apiUrl", it); onChanged()
                }
                InsetDivider()
                InputRow("请求路径", "Chat Completions 填 /chat/completions；Responses 填 /responses", profile.optString("apiPath")) {
                    model.setAiField(name, "apiPath", it); onChanged()
                }
                InsetDivider()
                SmallTitle(text = "API 密钥")
                BasicTextField(value = profile.optString("apiKey"), singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    textStyle = TextStyle(color = MiuixTheme.colorScheme.onSurface, fontSize = 14.sp),
                    decorationBox = { field -> Box {
                        if (profile.optString("apiKey").isBlank()) Text("请输入 API 密钥", color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 14.sp)
                        field()
                    } },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
                        .clip(RoundedCornerShape(10.dp)).background(MiuixTheme.colorScheme.secondaryVariant)
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    onValueChange = { model.setAiField(name, "apiKey", it); onChanged() })
                InsetDivider()
                ActionRow(if (loadingModels) "正在拉取模型" else "拉取模型列表", modelsResult) {
                    if (!loadingModels) {
                        val cfg = com.aeonlab.toolkit.hooks.items.autoreply.AutoReplyAiConfig(
                            profile.optString("apiKey"), profile.optString("apiUrl"),
                            profile.optString("apiPath", "/chat/completions"), profile.optString("modelName"),
                            profile.optString("systemPrompt"), 0, false)
                        loadingModels = true
                        scope.launch {
                            try {
                                availableModels = withContext(Dispatchers.IO) {
                                    com.aeonlab.toolkit.hooks.items.autoreply.AiReplyService.listModels(cfg)
                                }
                                modelsResult = if (availableModels.isEmpty()) "未取得模型，请检查地址、密钥或手动填写"
                                    else "已拉取 ${availableModels.size} 个模型，筛选后点按选择"
                            } finally { loadingModels = false }
                        }
                    }
                }
                if (availableModels.isNotEmpty()) {
                    InputRow("筛选模型", "按名称搜索", modelFilter) { modelFilter = it }
                    availableModels.filter { it.contains(modelFilter, true) }.take(30).forEach { candidate ->
                        ActionRow(candidate, if (candidate == profile.optString("modelName")) "当前模型" else "点按选择") {
                            model.setAiField(name, "modelName", candidate); onChanged()
                        }
                    }
                    if (availableModels.count { it.contains(modelFilter, true) } > 30) {
                        SmallTitle(text = "仅显示前 30 项，请输入名称缩小范围")
                    }
                }
                InsetDivider()
                InputRow("模型", "填写服务提供的完整模型名称", profile.optString("modelName")) {
                    model.setAiField(name, "modelName", it); onChanged()
                }
                InsetDivider()
                ActionRow(if (testing) "正在测试模型" else "模型连通测试", testResult) {
                    if (!testing) {
                        val config = com.aeonlab.toolkit.hooks.items.autoreply.AutoReplyAiConfig(
                            profile.optString("apiKey"), profile.optString("apiUrl"),
                            profile.optString("apiPath", "/chat/completions"), profile.optString("modelName"),
                            profile.optString("systemPrompt"), 0, false)
                        testing = true
                        scope.launch {
                            try {
                                testResult = withContext(Dispatchers.IO) {
                                    runCatching { com.aeonlab.toolkit.hooks.items.autoreply.AiReplyService.testAiConnectivity(config) }
                                        .getOrElse { com.aeonlab.toolkit.utils.HLog.e("[AeonLab:KeywordReply] 模型连通测试失败", it); "测试失败，请查看接口配置与网络" }
                                }
                            } finally { testing = false }
                        }
                    }
                }
                InsetDivider()
                InputRow("人设", "作为机器人的默认人设", profile.optString("systemPrompt"), minLines = 4) {
                    model.setAiField(name, "systemPrompt", it); onChanged()
                }
            } }
        }
    }
}
