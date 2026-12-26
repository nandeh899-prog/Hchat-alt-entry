package com.aeonlab.toolkit.hooks.items.stepmodify

import com.aeonlab.toolkit.hooks.core.BaseFeature
import com.aeonlab.toolkit.hooks.core.FeatureContext

class StepModifyFeature : BaseFeature() {
    private var runtime: StepModifyRuntime? = null

    override fun featureId(): String = ID

    override fun name(): String = "修改步数"

    override fun onFeatureInit(context: FeatureContext) {
        registerSettingsProvider(StepModifySettingsProvider())
    }

    override fun onFeatureInstall(context: FeatureContext) {
        runtime = StepModifyRuntime(context, ::logError).also { it.start() }
    }

    override fun onFeatureDestroy(context: FeatureContext) {
        runtime?.destroy()
        runtime = null
    }

    companion object {
        const val ID = "step_modify"
    }
}
