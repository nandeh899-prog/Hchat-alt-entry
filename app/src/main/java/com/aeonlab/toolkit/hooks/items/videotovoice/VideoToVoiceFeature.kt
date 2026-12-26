package com.aeonlab.toolkit.hooks.items.videotovoice

import com.aeonlab.toolkit.hooks.core.BaseFeature
import com.aeonlab.toolkit.hooks.core.FeatureContext

class VideoToVoiceFeature : BaseFeature() {
    private var runtime: VideoToVoiceRuntime? = null

    override fun featureId(): String = ID

    override fun name(): String = "视频转语音"

    override fun onFeatureInit(context: FeatureContext) {
        registerSettingsProvider(VideoToVoiceSettingsProvider())
    }

    override fun onFeatureInstall(context: FeatureContext) {
        runtime = VideoToVoiceRuntime(context, ::logError)
        fun schedule() = com.aeonlab.toolkit.hooks.core.DexInstallScheduler.schedule(ID, name()) { runtime?.install() == true }
        schedule()
        subscribe(com.aeonlab.toolkit.event.Events.DexReady::class.java) { schedule() }
    }

    override fun onFeatureDestroy(context: FeatureContext) {
        runtime?.destroy()
        runtime = null
    }

    companion object {
        const val ID = "video_to_voice"
    }
}
