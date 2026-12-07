package com.aeonlab.toolkit.hooks.items.script
import android.content.Context
import com.aeonlab.toolkit.hooks.core.FeatureContext
import java.io.File
object ScriptMessageHook { var ready = true; fun install(context: FeatureContext) = ready }
object ScriptPluginRuntime {
 data class ScriptPlugin(val id: String, val name: String, val dir: File, val mainFile: File,
  val author: String, val version: String, val updateTime: String)
 val loaded = mutableSetOf<String>()
 var failure = false
 fun setBuiltinEngine(context: Context, plugin: ScriptPlugin, enabled: Boolean): Result<Unit> = runCatching {
  if (failure) error("injected loader failure")
  if (enabled) { check(plugin.mainFile.isFile); loaded.add(plugin.id) } else loaded.remove(plugin.id)
 }
 fun callOpenSettings(id: String): Result<Unit> = runCatching { check(id in loaded) }
}
