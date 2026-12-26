package com.aeonlab.toolkit.hooks.items.chatmenulayout

import com.aeonlab.toolkit.hooks.core.BaseFeature
import com.aeonlab.toolkit.hooks.core.FeatureContext

class ChatMenuLayoutFeature : BaseFeature() {
    private var runtime: ChatMenuLayoutRuntime? = null

    override fun featureId(): String = ID

    override fun name(): String = "长按菜单布局"

    override fun onFeatureInit(context: FeatureContext) {
        registerSettingsProvider(ChatMenuLayoutSettingsProvider())
    }

    override fun onFeatureInstall(context: FeatureContext) {
        runtime = ChatMenuLayoutRuntime(context, ::logError).also { it.install() }
    }

    override fun onFeatureDestroy(context: FeatureContext) {
        runtime = null
    }

    companion object {
        const val ID = "chat_menu_layout"
    }
}
