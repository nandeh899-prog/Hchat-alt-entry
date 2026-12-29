package com.aeonlab.toolkit.ui.miuix

import android.content.Context
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.aeonlab.toolkit.hooks.items.homesidebar.HomeSidebarFeature
import com.aeonlab.toolkit.hooks.items.homesidebar.SidebarPolicy
import com.aeonlab.toolkit.ui.FeatureSettingsProvider
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.SmallTitle

@Composable
internal fun HomeSidebarMiuixPage(
    context: Context,
    provider: FeatureSettingsProvider,
    onBack: () -> Unit
) {
    val sp = remember(context) { com.aeonlab.toolkit.preferences.AeonLabStorage.preferences(context, HomeSidebarFeature.PREFS) }
    var order by remember { mutableStateOf(SidebarPolicy.order(sp.getString("order", "").orEmpty())) }
    var note by remember { mutableStateOf(sp.getString("signature", "").orEmpty()) }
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
            item { SmallTitle(text = "首页侧滑栏") }
            item {
                SettingsCard {
                    SwitchRow(
                        sp, "enabled", "启用负一屏",
                        "在微信首页打开卡片面板，聊天页不触发。", false
                    )
                    InsetDivider()
                    SwitchRow(sp, "titleEntry", "首页标题栏入口", "点击首页左上角按钮打开负一屏。", true)
                    InsetDivider()
                    SwitchRow(sp, "swipe", "右滑打开负一屏", "与系统返回手势冲突时请关闭。", false)
                    InsetDivider()
                    SwitchRow(
                        sp, "wideEdge", "加宽触发区域",
                        "避开系统返回区后，触发带宽度从 30 dp 增至 52 dp。", false
                    )
                    InsetDivider()
                    SwitchRow(
                        sp, "compact", "窄面板",
                        "默认占屏幕宽度 84%，开启后为 72%。", false
                    )
                }
            }
            item { SmallTitle(text = "本地卡片 · 按显示顺序排列") }
            order.forEachIndexed { index, key ->
                item(key = key) {
                    SettingsCard {
                        SwitchRow(sp, key, SidebarPolicy.labels.getValue(key), "", true)
                        if (key == "note") {
                            InsetDivider()
                            InputRow("文字签名", "最多 160 字，留空显示默认提示", note) {
                                note = it.take(160)
                                sp.edit().putString("signature", note).apply()
                            }
                        }
                        if (index > 0) {
                            InsetDivider()
                            ActionRow("移到最前", "当前第 ${index + 1} 项") {
                                order = listOf(key) + (order - key)
                                sp.edit().putString("order", order.joinToString(",")).apply()
                            }
                        }
                    }
                }
            }
        }
    }
}
