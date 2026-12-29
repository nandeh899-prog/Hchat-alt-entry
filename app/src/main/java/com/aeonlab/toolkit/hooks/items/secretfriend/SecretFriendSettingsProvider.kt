package com.aeonlab.toolkit.hooks.items.secretfriend

import com.aeonlab.toolkit.ui.FeatureSettingsProvider
import com.aeonlab.toolkit.ui.SimpleFeatureSettingsProvider

class SecretFriendSettingsProvider : SimpleFeatureSettingsProvider(
    SecretFriendFeature.ID,
    "密友功能",
    "名单内的人在微信里隐身（会话/通讯录/搜索/角标/通知），记录不删",
    FeatureSettingsProvider.CATEGORY_PRACTICAL
)
