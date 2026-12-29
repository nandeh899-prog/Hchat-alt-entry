package com.aeonlab.toolkit.hooks.items.homelistcard

import com.aeonlab.toolkit.ui.FeatureSettingsProvider
import com.aeonlab.toolkit.ui.SimpleFeatureSettingsProvider

class HomeListCardSettingsProvider : SimpleFeatureSettingsProvider(
    HomeListCardSettings.FEATURE_ID,
    "主界面列表栏",
    "将微信、通讯录、发现、我四个主界面列表每条改为毛玻璃圆角卡片",
    FeatureSettingsProvider.CATEGORY_PRACTICAL
)
