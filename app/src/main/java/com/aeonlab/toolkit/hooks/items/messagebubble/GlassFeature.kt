package com.aeonlab.toolkit.hooks.items.messagebubble

import com.aeonlab.toolkit.hooks.core.BaseFeature
import com.aeonlab.toolkit.hooks.core.FeatureContext
import com.aeonlab.toolkit.ui.FeatureSettingsProvider
import com.aeonlab.toolkit.ui.SimpleFeatureSettingsProvider

class GlassFeature : BaseFeature() {
    companion object {
        const val ID = "liquid_glass"
        const val PREFS = "AeonLab_liquid_glass"
    }
    override fun featureId() = ID
    override fun name() = "液态玻璃"

    override fun onFeatureInit(context: FeatureContext) {
        registerSettingsProvider(object : SimpleFeatureSettingsProvider(
            ID, "液态玻璃", "独立设置聊天气泡的玻璃质感和折射效果",
            FeatureSettingsProvider.CATEGORY_PRACTICAL
        ) {})
    }

    override fun onFeatureInstall(context: FeatureContext) = Unit
}
