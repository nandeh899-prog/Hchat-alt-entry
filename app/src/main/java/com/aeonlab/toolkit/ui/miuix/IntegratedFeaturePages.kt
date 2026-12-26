package com.aeonlab.toolkit.ui.miuix

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.aeonlab.toolkit.hooks.api.core.WeChatApis
import com.aeonlab.toolkit.hooks.items.stepmodify.StepModifySettings
import com.aeonlab.toolkit.hooks.items.voicecountdown.VoiceCountdownSettings
import com.aeonlab.toolkit.hooks.items.subscribe.RemoveSubscribeAdsFeature
import com.aeonlab.toolkit.hooks.items.chatmenulayout.ChatMenuLayoutSettings
import com.aeonlab.toolkit.hooks.items.videotovoice.VideoToVoiceSettings
import com.aeonlab.toolkit.preferences.AeonLabStorage
import com.aeonlab.toolkit.ui.FeatureSettingsProvider
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.SmallTitle

@Composable
internal fun ArticleFilterPage(
    context: Context,
    provider: FeatureSettingsProvider,
    onBack: () -> Unit
) {
    val listState = rememberLazyListState()
    val scrollBehavior = MiuixScrollBehavior()

    PageScaffold(
        title = provider.title(),
        largeTitle = provider.title(),
        scrollBehavior = scrollBehavior,
        bottomBar = { BottomActionBar("返回", onBack) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
            state = listState,
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 84.dp
            )
        ) {
            item { SmallTitle(text = "仅支持微信 8.0.80") }
            item {
                SettingsCard {
                    if (RemoveSubscribeAdsFeature.isSupportedVersion(context)) {
                        val prefs = remember(context, provider) {
                            com.aeonlab.toolkit.preferences.ConfigStore(context).getFeaturePrefs(provider.featureId())
                        }
                        SwitchRow(prefs, "enabled", provider.title(), "重新打开页面后生效", false)
                    } else {
                        SmallTitle(text = "当前微信版本不适用，未启用过滤")
                    }
                }
            }
        }
    }
}
@Composable
internal fun StepModifyMiuixPage(
    context: Context,
    provider: FeatureSettingsProvider,
    onBack: () -> Unit
) {
    val sp = remember(context) { StepModifySettings.preferences(context) }
    var stepsText by remember { mutableStateOf(StepModifySettings.steps(context).toString()) }
    var rangeEnabled by remember { mutableStateOf(StepModifySettings.randomRange(context)) }
    var minText by remember { mutableStateOf(StepModifySettings.minSteps(context).toString()) }
    var maxText by remember { mutableStateOf(StepModifySettings.maxSteps(context).toString()) }
    val scrollBehavior = MiuixScrollBehavior()
    PageScaffold(
        title = provider.title(),
        largeTitle = provider.title(),
        scrollBehavior = scrollBehavior,
        bottomBar = { BottomActionBar("返回", onBack) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 84.dp
            )
        ) {
            item { SmallTitle(text = "目标步数") }
            item {
                SettingsCard {
                    SwitchRow(
                        checked = rangeEnabled,
                        title = "区间随机",
                        summary = "每次上报在最小值和最大值之间随机取步数",
                    ) { checked ->
                        rangeEnabled = checked
                        sp.edit().putBoolean(StepModifySettings.KEY_RANDOM_RANGE, checked).apply()
                    }
                    if (rangeEnabled) {
                        NumberInputRow(
                            title = "最小步数",
                            summary = "范围 " + StepModifySettings.MIN_STEPS + " - " + StepModifySettings.MAX_STEPS,
                            value = minText
                        ) { raw ->
                            val text = raw.filter { it.isDigit() }.take(5)
                            minText = text
                            val value = (text.toIntOrNull() ?: StepModifySettings.DEFAULT_MIN_STEPS)
                                .coerceIn(StepModifySettings.MIN_STEPS, StepModifySettings.MAX_STEPS)
                            sp.edit().putInt(StepModifySettings.KEY_MIN_STEPS, value).apply()
                        }
                        NumberInputRow(
                            title = "最大步数",
                            summary = "需大于最小步数",
                            value = maxText
                        ) { raw ->
                            val text = raw.filter { it.isDigit() }.take(5)
                            maxText = text
                            val value = (text.toIntOrNull() ?: StepModifySettings.DEFAULT_MAX_STEPS)
                                .coerceIn(StepModifySettings.MIN_STEPS, StepModifySettings.MAX_STEPS)
                            sp.edit().putInt(StepModifySettings.KEY_MAX_STEPS, value).apply()
                        }
                    } else {
                        NumberInputRow(
                            title = "固定步数",
                            summary = "范围 " + StepModifySettings.MIN_STEPS + " - " + StepModifySettings.MAX_STEPS,
                            value = stepsText
                        ) { raw ->
                            val text = raw.filter { it.isDigit() }.take(5)
                            stepsText = text
                            val value = (text.toIntOrNull() ?: StepModifySettings.DEFAULT_STEPS)
                                .coerceIn(StepModifySettings.MIN_STEPS, StepModifySettings.MAX_STEPS)
                            sp.edit().putInt(StepModifySettings.KEY_STEPS, value).apply()
                        }
                    }
                }
            }
            item { SmallTitle(text = "上传") }
            item {
                SettingsCard {
                    SwitchRow(
                        sp = sp,
                        key = StepModifySettings.KEY_AUTO_DAILY,
                        title = "每天自动上传",
                        summary = "默认关闭。开启后重启微信生效，失败将重试或回前台补传",
                        defaultValue = StepModifySettings.DEFAULT_AUTO_DAILY
                    )
                    ActionRow(
                        title = "立即上传",
                        summary = "按当前设置立即上报微信运动（区间模式会随机取值）"
                    ) { uploadSteps(context) }
                }
            }
            item { SmallTitle(text = "说明") }
            item {
                SettingsCard {
                    ActionRow(
                        title = "覆盖范围",
                        summary = "上报可能影响运动排行榜，提交请求不代表服务器已接受"
                    ) {}
                }
            }
        }
    }
}

private fun uploadSteps(context: Context) {
    val steps = StepModifySettings.resolveSteps(context)
    Thread {
        val ok = runCatching {
            WeChatApis.messages()?.uploadDeviceStep(steps.toLong()) == true
        }.getOrDefault(false)
        if (ok) {
            val sp = StepModifySettings.preferences(context)
            sp.edit().putString(StepModifySettings.KEY_LAST_UPLOAD_DATE, StepModifySettings.todayKey()).apply()
        }
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(
                context,
                if (ok) "已提交步数请求：" + steps else "步数上传失败，请确认微信版本与 API 可用",
                Toast.LENGTH_SHORT
            ).show()
        }
    }.start()
}

@Composable
internal fun VoiceCountdownMiuixPage(
    context: Context,
    provider: FeatureSettingsProvider,
    onBack: () -> Unit
) {
    val listState = rememberLazyListState()
    val scrollBehavior = MiuixScrollBehavior()

    PageScaffold(
        title = provider.title(),
        largeTitle = provider.title(),
        scrollBehavior = scrollBehavior,
        bottomBar = { BottomActionBar("返回", onBack) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
            state = listState,
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 84.dp
            )
        ) {
            item { SmallTitle(text = "聊天语音") }
            item {
                SettingsCard {
                    var enabled by remember { mutableStateOf(VoiceCountdownSettings.enabled(context)) }
                    SwitchRow(enabled, "语音播放倒计时", "在会话标题后显示剩余秒数，停止时还原") { next ->
                        if (VoiceCountdownSettings.setEnabled(context, next)) {
                            enabled = next
                            com.aeonlab.toolkit.hooks.items.voicecountdown.VoiceCountdownRuntime.notifySettingsChanged()
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ChatMenuLayoutMiuixPage(
    context: Context,
    provider: FeatureSettingsProvider,
    onBack: () -> Unit
) {
    val sp = remember { AeonLabStorage.preferences(context, ChatMenuLayoutSettings.PREFS_NAME) }
    val listState = rememberLazyListState()
    val scrollBehavior = MiuixScrollBehavior()

    PageScaffold(
        title = provider.title(),
        largeTitle = provider.title(),
        scrollBehavior = scrollBehavior,
        bottomBar = { BottomActionBar("返回", onBack) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
            state = listState,
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 84.dp
            )
        ) {
            item { SmallTitle(text = "聊天菜单") }
            item {
                SettingsCard {
                    SwitchRow(sp, ChatMenuLayoutSettings.KEY_ENABLE, "长按菜单布局", "重新打开菜单后生效", false)
                    InsetDivider()
                    var rows by remember { mutableStateOf(ChatMenuLayoutSettings.rows(sp).toString()) }
                    NumberInputRow("可见行数", "1～6，有效值自动保存", rows) { raw ->
                        rows = raw
                        raw.toIntOrNull()?.takeIf { it in 1..6 }?.let { sp.edit().putInt(ChatMenuLayoutSettings.KEY_ROWS, it).apply() }
                    }
                    InsetDivider()
                    var columns by remember { mutableStateOf(ChatMenuLayoutSettings.columns(sp).toString()) }
                    NumberInputRow("每行项目", "2～9，有效值自动保存", columns) { raw ->
                        columns = raw
                        raw.toIntOrNull()?.takeIf { it in 2..9 }?.let { sp.edit().putInt(ChatMenuLayoutSettings.KEY_COLUMNS, it).apply() }
                    }
                    InsetDivider()
                    var scale by remember { mutableStateOf(ChatMenuLayoutSettings.scale(sp).toString()) }
                    NumberInputRow("缩放百分比", "50～150，有效值自动保存", scale) { raw ->
                        scale = raw
                        raw.toIntOrNull()?.takeIf { it in 50..150 }?.let { sp.edit().putInt(ChatMenuLayoutSettings.KEY_SCALE, it).apply() }
                    }
                }
            }
        }
    }
}

@Composable
internal fun VideoToVoiceMiuixPage(
    context: Context,
    provider: FeatureSettingsProvider,
    onBack: () -> Unit
) {
    val sp = remember { AeonLabStorage.preferences(context, VideoToVoiceSettings.PREFS_NAME) }
    val listState = rememberLazyListState()
    val scrollBehavior = MiuixScrollBehavior()

    PageScaffold(
        title = provider.title(),
        largeTitle = provider.title(),
        scrollBehavior = scrollBehavior,
        bottomBar = { BottomActionBar("返回", onBack) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection),
            state = listState,
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 84.dp
            )
        ) {
            item { SmallTitle(text = "聊天语音") }
            item {
                SettingsCard {
                    SwitchRow(sp, VideoToVoiceSettings.KEY_ENABLE, "聊天视频转语音", "长按视频进入裁剪和分割页，未下载时会使用网络，选择收件人后手动发送", false)
                }
            }
        }
    }
}


@Composable
internal fun FriendRemarkOptions(sp: SharedPreferences, key: String) {
    SwitchRow(sp, key + "_empty", "仅备注为空时写入", "读取不到联系人时也跳过", false)
    InsetDivider()
    var delayText by remember(key) { mutableStateOf(sp.getString(key + "_delay", "0").orEmpty()) }
    InputRow("备注延迟（秒）", "0～60，0 为立即写入", delayText) { value ->
        if (value.isEmpty() || (value.toIntOrNull() ?: -1) in 0..60) {
            delayText = value
            sp.edit().putString(key + "_delay", value.ifEmpty { "0" }).apply()
        }
    }
    InsetDivider()
}
