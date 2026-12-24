package com.aeonlab.toolkit.hooks.items.messagebubble

import com.aeonlab.toolkit.ui.FeatureSettingsProvider
import com.aeonlab.toolkit.ui.SimpleFeatureSettingsProvider

class MessageBubbleSettingsProvider : SimpleFeatureSettingsProvider(
    MessageBubbleFeature.ID,
    "消息气泡",
    "液态玻璃聊天气泡与自定义图片气泡，自动适配深浅色模式",
    FeatureSettingsProvider.CATEGORY_PRACTICAL
)
