package com.aeonlab.toolkit.ui.miuix

import android.content.Context
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.aeonlab.toolkit.hooks.items.linkparse.LinkParseSettings
import com.aeonlab.toolkit.preferences.AeonLabStorage
import com.aeonlab.toolkit.ui.FeatureSettingsProvider
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.SmallTitle

@Composable
internal fun LinkParseMainPage(
    context: Context,
    provider: FeatureSettingsProvider,
    allowedTalkers: Set<String>,
    onBack: () -> Unit,
    onPickTalkers: () -> Unit
) {
    val prefs = remember { AeonLabStorage.preferences(context, LinkParseSettings.PREFS_NAME) }
    val scroll = MiuixScrollBehavior()
    PageScaffold(
        title = provider.title(),
        largeTitle = provider.title(),
        scrollBehavior = scroll,
        bottomBar = { BottomActionBar("返回", onBack) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection),
            state = rememberLazyListState(),
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 84.dp
            )
        ) {
            item { SmallTitle(text = "链接解析") }
            item {
                SettingsCard {
                    SwitchRow(
                        prefs,
                        LinkParseSettings.KEY_ENABLE,
                        "启用链接解析",
                        "自动解析你在任意聊天发送的公开作品链接，并将媒体发回原聊天；他人仅限白名单",
                        false
                    )
                    InsetDivider()
                    SwitchRow(prefs, LinkParseSettings.KEY_DOUYIN, "抖音", "识别公开作品链接", false)
                    InsetDivider()
                    SwitchRow(prefs, LinkParseSettings.KEY_XHS, "小红书", "识别公开作品链接", false)
                    InsetDivider()
                    ActionRow(
                        "允许他人链接解析的聊天",
                        if (allowedTalkers.isEmpty()) "未选择" else "已选 ${allowedTalkers.size} 个聊天",
                        onPickTalkers
                    )
                    InsetDivider()
                    SwitchRow(
                        prefs,
                        LinkParseSettings.KEY_GROUP_AT_ME_ONLY,
                        "群聊仅 @我触发",
                        "仅限制允许聊天中的其他群成员；不影响你自己和私聊",
                        false
                    )
                }
            }
        }
    }
}
