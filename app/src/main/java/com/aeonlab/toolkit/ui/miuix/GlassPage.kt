package com.aeonlab.toolkit.ui.miuix

import android.content.Context
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.aeonlab.toolkit.hooks.items.messagebubble.GlassFeature
import com.aeonlab.toolkit.ui.FeatureSettingsProvider
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.SmallTitle

@Composable
internal fun GlassMiuixPage(
    context: Context,
    provider: FeatureSettingsProvider,
    onBack: () -> Unit
) {
    val sp = remember(context) { com.aeonlab.toolkit.preferences.AeonLabStorage.preferences(context, GlassFeature.PREFS) }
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
            item { SmallTitle(text = "独立美化 · 气泡重进聊天生效，菜单下次打开生效") }
            item {
                SettingsCard {
                    SwitchRow(sp, "enabled", "启用液态玻璃", "不依赖主题美化。关闭后按原有图片气泡或微信默认样式显示。", false)
                    InsetDivider()
                    SwitchRow(sp, "bubbles", "聊天气泡", "普通消息优先显示玻璃气泡，系统消息保持原设置。", true)
                    InsetDivider()
                    SwitchRow(sp, "homeMenu", "首页右上角菜单", "为可识别的简体中文「＋」菜单添加玻璃背景，下次打开生效。", false)
                    InsetDivider()
                    SwitchRow(sp, "homeRows", "首页四页玻璃卡片", "为微信、通讯录、发现和我的可识别列表行添加玻璃背景，不改变行距。", false)
                    InsetDivider()
                    SwitchRow(sp, "homeTabs", "首页分组栏", "为已启用的会话分组栏添加玻璃底色，不改变标签位置。", false)
                    InsetDivider()
                    SwitchRow(sp, "chatTop", "悬浮标题栏", "仅美化聊天页内的标题栏，不改首页标题栏。", false)
                    InsetDivider()
                    SwitchRow(sp, "chatBottom", "悬浮输入栏", "输入行无需聚焦即可应用悬浮样式，保留原有按钮位置。", false)
                    InsetDivider()
                    SwitchRow(sp, "menu", "聊天长按菜单", "为可识别的图标菜单添加玻璃背景，无需开启长按菜单布局。", false)
                    InsetDivider()
                    SwitchRow(sp, "tint", "区分发出消息", "为自己发出的气泡添加浅绿色调。", true)
                    InsetDivider()
                    SwitchRow(sp, "wallpaper", "壁纸折射", "气泡使用聊天壁纸，首页卡片和菜单使用工具箱主题壁纸。没有可用壁纸时显示渐变高光，不截屏。", true)
                    InsetDivider()
                    SwitchRow(sp, "round", "较大圆角", "圆角半径由 14 dp 调整为 20 dp。", false)
                }
            }
        }
    }
}
