package com.aeonlab.toolkit.hooks.core
import android.content.Context
class FeatureContext(private val host: Context, private val module: Context) { fun hostContext() = host; fun moduleContext() = module }
abstract class BaseFeature {
 abstract fun featureId(): String
 abstract fun name(): String
 open fun onFeatureInit(context: FeatureContext) {}
 abstract fun onFeatureInstall(context: FeatureContext)
 open fun onFeatureDestroy(context: FeatureContext) {}
 fun registerSettingsProvider(provider: Any) {}
 fun <T> subscribe(type: Class<T>, action: (T) -> Unit) {}
}
object DexInstallScheduler {
 enum class Stage { WARMUP }
 fun schedule(id: String, name: String, stage: Stage, work: () -> Boolean) {}
}
