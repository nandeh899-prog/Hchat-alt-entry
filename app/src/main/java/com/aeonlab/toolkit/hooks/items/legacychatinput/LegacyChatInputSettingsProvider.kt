package com.aeonlab.toolkit.hooks.items.legacychatinput

import com.aeonlab.toolkit.ui.FeatureSettingsProvider
import com.aeonlab.toolkit.ui.SimpleFeatureSettingsProvider

class LegacyChatInputSettingsProvider : SimpleFeatureSettingsProvider(
    LegacyChatInputFeature.ID,
    "恢复旧版聊天输入框",
    "恢复微信原生旧版聊天输入栏；与输入框提示相互独立",
    FeatureSettingsProvider.CATEGORY_PRACTICAL
)
