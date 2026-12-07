package com.aeonlab.toolkit.hooks.items.keywordreply
import android.content.Context
import android.content.AssetManager
import com.aeonlab.toolkit.hooks.core.FeatureContext
import com.aeonlab.toolkit.hooks.items.script.ScriptMessageHook
import com.aeonlab.toolkit.hooks.items.script.ScriptPluginRuntime
import com.aeonlab.toolkit.preferences.AeonLabStorage
import java.io.File
import java.nio.file.Files
fun main(args: Array<String>) {
 var checks = 0
 fun verify(ok: Boolean) { check(ok) { "assertion ${checks+1}" }; checks++ }
 val files = Files.createTempDirectory("keyword-private-").toFile()
 val context = Context(files, AssetManager(File(args[0])))
 val owner = FeatureContext(context, context)
 verify(KeywordReplyRuntime.reload().isFailure)
 KeywordReplyRuntime.attach(owner)
 verify(!KeywordReplyRuntime.enabled(context))
 verify(KeywordReplyRuntime.reload().isSuccess)
 verify(!File(files,"AeonLab/keyword_reply").exists())
 AeonLabStorage.prefs.enabled = true
 ScriptMessageHook.ready = false
 verify(KeywordReplyRuntime.reload().isFailure)
 verify(ScriptPluginRuntime.loaded.isEmpty())
 ScriptMessageHook.ready = true
 verify(KeywordReplyRuntime.reload().isSuccess)
 verify(KeywordReplyRuntime.openSettings().isSuccess)
 val dir = File(files,"AeonLab/keyword_reply")
 val main = File(dir,"main.java")
 verify(main.readText().contains("void onHandleMsg"))
 val config = File(dir,"config.prop"); config.writeText("kr_rules=private rules")
 val original = main.readText(); main.writeText("stale source")
 verify(KeywordReplyRuntime.reload().isSuccess)
 verify(main.readText() == original)
 verify(config.readText() == "kr_rules=private rules")
 ScriptPluginRuntime.loaded.add("external")
 AeonLabStorage.prefs.enabled = false
 verify(KeywordReplyRuntime.reload().isSuccess)
 verify(KeywordReplyRuntime.ENGINE_ID !in ScriptPluginRuntime.loaded)
 verify("external" in ScriptPluginRuntime.loaded)
 verify(KeywordReplyRuntime.openSettings().isFailure)
 AeonLabStorage.prefs.enabled = true
 ScriptPluginRuntime.failure = true
 verify(KeywordReplyRuntime.reload().isFailure)
 ScriptPluginRuntime.failure = false
 verify(KeywordReplyRuntime.reload().isSuccess)
 // 模块 Context 拿不到资源时必须给出明确原因，不能伪装成“插件未开启”。
 context.assets.fail = true
 val missing = KeywordReplyRuntime.reload()
 verify(missing.isFailure)
 verify(missing.exceptionOrNull()?.message?.contains("资源") == true)
 // 宿主无法访问模块 Context / PackageManager 时，使用现代框架给出的 APK 路径。
 val apk = File(files,"module.apk")
 java.util.zip.ZipOutputStream(apk.outputStream()).use { zip ->
  for (name in listOf("main.java", "ai_engine.java", "diange_engine.java")) {
   zip.putNextEntry(java.util.zip.ZipEntry("assets/keyword_reply/$name"))
   zip.write(File(args[0],"keyword_reply/$name").readBytes())
   zip.closeEntry()
  }
 }
 com.aeonlab.toolkit.xposed.compat.CompatRuntime.apk = apk.absolutePath
 main.writeText("stale again")
 verify(KeywordReplyRuntime.reload().isSuccess)
 verify(main.readText() == original)
 verify(File(dir,"ai_engine.java").length() > 0)
 verify(File(dir,"diange_engine.java").length() > 0)
 verify(config.readText() == "kr_rules=private rules")
 com.aeonlab.toolkit.xposed.compat.CompatRuntime.apk = null
 context.assets.fail = false
 verify(KeywordReplyRuntime.reload().isSuccess)
 KeywordReplyRuntime.detach(FeatureContext(context, context))
 verify(KeywordReplyRuntime.ENGINE_ID in ScriptPluginRuntime.loaded)
 KeywordReplyRuntime.detach(owner)
 verify(KeywordReplyRuntime.ENGINE_ID !in ScriptPluginRuntime.loaded)
 verify(KeywordReplyRuntime.reload().isFailure)
 files.deleteRecursively()
 println("Keyword engine lifecycle: $checks assertions passed")
}
