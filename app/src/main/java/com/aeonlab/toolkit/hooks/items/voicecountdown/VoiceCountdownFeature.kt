package com.aeonlab.toolkit.hooks.items.voicecountdown

import com.aeonlab.toolkit.event.Events
import com.aeonlab.toolkit.hooks.core.BaseFeature
import com.aeonlab.toolkit.hooks.core.DexInstallScheduler
import com.aeonlab.toolkit.hooks.core.FeatureContext

class VoiceCountdownFeature : BaseFeature() {
    private var runtime: VoiceCountdownRuntime? = null

    override fun featureId(): String = ID

    override fun name(): String = "语音播放倒计时"

    override fun onFeatureInit(context: FeatureContext) {
        registerSettingsProvider(VoiceCountdownSettingsProvider())
    }

    override fun onFeatureInstall(context: FeatureContext) {
        runtime = VoiceCountdownRuntime(context)
        scheduleInstall()
        subscribe(Events.DexReady::class.java) { scheduleInstall() }
    }

    override fun onFeatureDestroy(context: FeatureContext) {
        runtime?.destroy()
        runtime = null
    }

    private fun scheduleInstall() {
        DexInstallScheduler.schedule(ID, name()) { runtime?.install() == true }
    }

    companion object {
        const val ID = "voice_countdown"
    }
}
