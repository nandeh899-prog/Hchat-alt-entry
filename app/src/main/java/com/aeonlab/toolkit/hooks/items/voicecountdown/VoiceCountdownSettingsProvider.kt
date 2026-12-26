package com.aeonlab.toolkit.hooks.items.voicecountdown

import com.aeonlab.toolkit.ui.FeatureSettingsProvider
import com.aeonlab.toolkit.ui.SimpleFeatureSettingsProvider

class VoiceCountdownSettingsProvider : SimpleFeatureSettingsProvider(
    VoiceCountdownFeature.ID,
    "语音播放倒计时",
    "播放语音消息时在会话标题后面显示剩余秒数",
    FeatureSettingsProvider.CATEGORY_PRACTICAL
)
