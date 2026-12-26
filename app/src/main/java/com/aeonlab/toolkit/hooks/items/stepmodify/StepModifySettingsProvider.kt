package com.aeonlab.toolkit.hooks.items.stepmodify

import com.aeonlab.toolkit.ui.FeatureSettingsProvider
import com.aeonlab.toolkit.ui.SimpleFeatureSettingsProvider

class StepModifySettingsProvider : SimpleFeatureSettingsProvider(
    StepModifyFeature.ID,
    "修改步数",
    "按设置的步数上报微信运动，可选每天自动上传，失败自动重试并在回到微信时补传",
    FeatureSettingsProvider.CATEGORY_ENHANCE
)
