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
                        "自动与长按解析共用此开关及平台设置，解析结果发送到原聊天",
                        false
                    )
                    InsetDivider()
                    SwitchRow(prefs, LinkParseSettings.KEY_DOUYIN, "抖音", "识别公开作品链接", false)
                    InsetDivider()
                    SwitchRow(prefs, LinkParseSettings.KEY_XHS, "小红书", "识别公开作品链接", false)
                }
            }
            item { SmallTitle(text = "多平台视频解析 · 可选") }
            item {
                SettingsCard {
                    SwitchRow(prefs, LinkParseSettings.KEY_KIT9, "Kit9 聚合解析", "优先向 apis.kit9.cn 提交作品链接，扩展快手、B站、微视、TikTok、西瓜视频等平台", false)
                    InsetDivider()
                    SwitchRow(prefs, LinkParseSettings.KEY_GY, "鬼鬼通用解析", "向 jx.368518607.xyz 提交作品链接；Kit9 失败或关闭时使用。抖音、小红书最后使用内置解析", false)
                }
            }
            item { SmallTitle(text = "自动解析规则") }
            item {
                SettingsCard {
                    SwitchRow(prefs, LinkParseSettings.KEY_AUTO_VIDEO, "自动解析视频", "发送原作品视频，可与音频同时开启", true)
                    InsetDivider()
                    SwitchRow(prefs, LinkParseSettings.KEY_AUTO_AUDIO, "自动解析音频", "将获授权的视频音轨转换为微信语音，可单独开启", false)
                    InsetDivider()
                    SwitchRow(prefs, LinkParseSettings.KEY_AUTO_GALLERY, "自动解析图集", "发送作品图片及动图", true)
                }
            }
            item { SmallTitle(text = "自动解析范围 · 自己发送的链接不限聊天") }
            item {
                SettingsCard {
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
            item { SmallTitle(text = "聊天长按菜单") }
            item {
                SettingsCard {
                    SwitchRow(prefs, LinkParseSettings.KEY_MENU_VIDEO, "长按解析视频", "长按作品链接，选择「解析」→「提取视频」，发送到原聊天", false)
                    InsetDivider()
                    SwitchRow(prefs, LinkParseSettings.KEY_MENU_AUDIO, "长按解析音频", "选择「解析」→「提取音频」，发送微信语音；手动操作不受自动规则和白名单限制", false)
                }
            }
        }
    }
}
