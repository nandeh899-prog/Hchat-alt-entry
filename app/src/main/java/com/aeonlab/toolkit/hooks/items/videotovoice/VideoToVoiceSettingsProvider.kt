package com.aeonlab.toolkit.hooks.items.videotovoice

import com.aeonlab.toolkit.ui.FeatureSettingsProvider
import com.aeonlab.toolkit.ui.SimpleFeatureSettingsProvider

class VideoToVoiceSettingsProvider : SimpleFeatureSettingsProvider(
    VideoToVoiceFeature.ID,
    "视频转语音",
    "长按聊天里的视频消息，把视频声音转成语音消息，发送前可选择发送对象",
    FeatureSettingsProvider.CATEGORY_PRACTICAL
)
