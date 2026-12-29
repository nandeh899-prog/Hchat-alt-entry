package com.aeonlab.toolkit.hooks.items.quicktoolbar

import com.aeonlab.toolkit.ui.FeatureSettingsProvider
import com.aeonlab.toolkit.ui.SimpleFeatureSettingsProvider

class QuickToolbarSettingsProvider : SimpleFeatureSettingsProvider(
    QuickToolbarSettings.FEATURE_ID,
    "快捷工具栏",
    "在输入框上方常驻显示聊天常用功能",
    FeatureSettingsProvider.CATEGORY_PRACTICAL
)
