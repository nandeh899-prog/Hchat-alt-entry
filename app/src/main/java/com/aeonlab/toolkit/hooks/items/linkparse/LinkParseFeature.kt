package com.aeonlab.toolkit.hooks.items.linkparse

import com.aeonlab.toolkit.event.Events
import com.aeonlab.toolkit.hooks.core.DexInstallScheduler
import com.aeonlab.toolkit.hooks.core.BaseFeature
import com.aeonlab.toolkit.hooks.core.FeatureContext
import com.aeonlab.toolkit.ui.FeatureSettingsProvider
import com.aeonlab.toolkit.ui.SimpleFeatureSettingsProvider

class LinkParseFeature : BaseFeature() {
    private var runtime: LinkParseRuntime? = null
    override fun featureId() = ID
    override fun name() = "链接解析"
    override fun onFeatureInit(context: FeatureContext) {
        registerSettingsProvider(LinkParseSettingsProvider())
    }
    override fun onFeatureInstall(context: FeatureContext) {
        runtime = LinkParseRuntime(context).also { it.install { subscription -> trackSubscription(subscription) } }
        scheduleMenu()
        subscribe(Events.DexReady::class.java) { scheduleMenu() }
    }
    private fun scheduleMenu() {
        DexInstallScheduler.schedule("link_parse_menu", "链接解析长按菜单") {
            runtime?.installMenu() == true
        }
    }
    override fun onFeatureDestroy(context: FeatureContext) {
        runtime?.destroy()
        runtime = null
    }
    companion object { const val ID = "link_parse" }
}

private class LinkParseSettingsProvider : SimpleFeatureSettingsProvider(
    LinkParseFeature.ID, "链接解析", "识别抖音、小红书公开作品链接", FeatureSettingsProvider.CATEGORY_PRACTICAL
)
