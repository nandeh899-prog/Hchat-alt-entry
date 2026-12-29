package com.aeonlab.toolkit.hooks.items.messagebubble

import com.aeonlab.toolkit.hooks.items.conversationtabs.HomeGlassRuntime
import com.aeonlab.toolkit.hooks.core.BaseFeature
import com.aeonlab.toolkit.hooks.core.FeatureContext
import com.aeonlab.toolkit.ui.FeatureSettingsProvider
import com.aeonlab.toolkit.ui.SimpleFeatureSettingsProvider

class GlassFeature : BaseFeature() {
    private var homeGlass: HomeGlassRuntime? = null
    companion object {
        @Volatile private var bars: ChatBarRuntime? = null
        internal fun attachFooter(view: Any?) {
            if (view is android.view.ViewGroup) bars?.attach(view)
        }
        const val ID = "liquid_glass"
        const val PREFS = "AeonLab_liquid_glass"
    }
    override fun featureId() = ID
    override fun name() = "液态玻璃"

    override fun onFeatureInit(context: FeatureContext) {
        registerSettingsProvider(object : SimpleFeatureSettingsProvider(
            ID, "液态玻璃", "聊天气泡、长按菜单、悬浮栏、首页卡片、菜单和分组栏的独立样式",
            FeatureSettingsProvider.CATEGORY_PRACTICAL
        ) {})
    }

    override fun onFeatureInstall(context: FeatureContext) {
        val prefs = com.aeonlab.toolkit.preferences.AeonLabStorage.preferences(context.hostContext(), PREFS)
        bars?.close()
        bars = ChatBarRuntime(prefs, ::logError)
        homeGlass?.close()
        val runtime = HomeGlassRuntime(prefs, ::logError)
        homeGlass = runtime
        runCatching { runtime.install(context.hostClassLoader()) }
            .onFailure {
                runtime.close()
                homeGlass = null
                logError("首页玻璃初始化失败", it)
            }
    }
    override fun onFeatureDestroy(context: FeatureContext) {
        bars?.close()
        bars = null
        homeGlass?.close()
        homeGlass = null
    }
}
