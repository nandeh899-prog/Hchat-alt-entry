package com.aeonlab.toolkit.hooks.items.chatmenulayout

import com.aeonlab.toolkit.ui.FeatureSettingsProvider
import com.aeonlab.toolkit.ui.SimpleFeatureSettingsProvider

class ChatMenuLayoutSettingsProvider : SimpleFeatureSettingsProvider(
    ChatMenuLayoutFeature.ID,
    "长按菜单布局",
    "自定义聊天消息长按菜单的显示行数、每行功能数与整体缩放",
    FeatureSettingsProvider.CATEGORY_PRACTICAL
)
