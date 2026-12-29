package com.aeonlab.toolkit.hooks.items.floatingchattopbar

import com.aeonlab.toolkit.ui.FeatureSettingsProvider
import com.aeonlab.toolkit.ui.SimpleFeatureSettingsProvider

class FloatingChatTopBarSettingsProvider : SimpleFeatureSettingsProvider(
    FloatingChatTopBarSettings.FEATURE_ID,
    "悬浮聊天顶栏",
    "将聊天顶栏显示为悬浮样式",
    FeatureSettingsProvider.CATEGORY_PRACTICAL
)
