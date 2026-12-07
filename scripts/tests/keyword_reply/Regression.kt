package com.aeonlab.toolkit.hooks.items.keywordreply
import android.content.Context
import android.content.AssetManager
import com.aeonlab.toolkit.hooks.core.FeatureContext
import com.aeonlab.toolkit.preferences.AeonLabStorage
import java.io.File
import java.nio.file.Files
fun main() {
 var checks=0
 fun verify(ok:Boolean) {check(ok) {"assertion ${checks+1}"};checks++}
 val files=Files.createTempDirectory("keyword-lifecycle-").toFile()
 try {
 val context=Context(files,AssetManager(files))
 val owner=FeatureContext(context,context)
 verify(KeywordReplyRuntime.reload().isFailure)
 KeywordReplyRuntime.attach(owner)
 verify(KeywordReplyRuntime.reload().isSuccess)
 verify(!File(files,"AeonLab/keyword_reply").exists())
 AeonLabStorage.prefs.enabled=true
 verify(KeywordReplyRuntime.reload().isSuccess)
 verify(com.aeonlab.toolkit.hooks.api.core.WeChatApis.changes.listeners.size==1)
 verify(KeywordReplyRuntime.reload().isSuccess)
 verify(com.aeonlab.toolkit.hooks.api.core.WeChatApis.changes.listeners.size==1)
 AeonLabStorage.prefs.enabled=false
 verify(KeywordReplyRuntime.reload().isSuccess)
 verify(com.aeonlab.toolkit.hooks.api.core.WeChatApis.changes.listeners.isEmpty())
 KeywordReplyRuntime.detach(owner)
 verify(KeywordReplyRuntime.reload().isFailure)
 } finally {files.deleteRecursively()}
 println("Keyword native lifecycle: $checks assertions passed")
}
