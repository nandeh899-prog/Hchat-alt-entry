package com.aeonlab.toolkit.hooks.items.screenshotmenu

import com.aeonlab.toolkit.ui.FeatureSettingsProvider
import com.aeonlab.toolkit.ui.SimpleFeatureSettingsProvider

class ScreenShotMenuBlockSettingsProvider : SimpleFeatureSettingsProvider(
    ScreenShotMenuBlockFeature.ID,
    "屏蔽截图悬浮菜单",
    "截图后不显示右下角「转发截图 / AI处理」悬浮操作条",
    FeatureSettingsProvider.CATEGORY_PRACTICAL
)
