package com.aeonlab.toolkit.hooks.items.musicorder

import com.aeonlab.toolkit.ui.FeatureSettingsProvider
import com.aeonlab.toolkit.ui.SimpleFeatureSettingsProvider

class QQMusicOrderSettingsProvider : SimpleFeatureSettingsProvider(
    QQMusicOrderFeature.ID,
    "QQ点歌",
    "通过独立卡片、语音触发词选择对应的单一投递方式",
    FeatureSettingsProvider.CATEGORY_ENTERTAINMENT
)
