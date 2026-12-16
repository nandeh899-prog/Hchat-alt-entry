package com.aeonlab.toolkit.ui.miuix

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aeonlab.toolkit.hooks.items.keywordreply.*
import com.aeonlab.toolkit.utils.HLog
import com.aeonlab.toolkit.xposed.compat.XC_MethodHook
import com.aeonlab.toolkit.xposed.compat.XposedBridge
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior

/** 页面退出后释放回调；后台读写只使用应用 Context 与不可变导出文本。 */
internal object KeywordRuleDocumentPicker {
    private val ids = java.util.concurrent.atomic.AtomicInteger(52100)
    private val hooked = HashSet<Class<*>>()
    private var pending: Session? = null
    class Session(val export: String?, callback: (Result<String>) -> Unit) {
        val code = ids.incrementAndGet()
        private var receiver: ((Result<String>) -> Unit)? = callback
        @Synchronized fun active() = receiver != null
        @Synchronized fun cancel() { receiver = null }
        @Synchronized fun deliver(result: Result<String>) { val callback = receiver; receiver = null; callback?.invoke(result) }
    }
    @Synchronized fun cancel(session: Session) { session.cancel(); if (pending === session) pending = null }
    @Synchronized fun launch(activity: Activity, session: Session) {
        pending?.cancel(); pending = session
        try {
            check(session.code < 65535) { "请重启微信后重新选择文件" }
            for (type in listOf(activity.javaClass, Activity::class.java)) {
                if (type in hooked) continue
                XposedBridge.hookAllMethods(type, "onActivityResult", object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val code = param.args.getOrNull(0) as? Int ?: return
                        val owner = param.thisObject as? Activity ?: return
                        val target = synchronized(KeywordRuleDocumentPicker) {
                            pending?.takeIf { it.code == code }?.also { pending = null }
                        } ?: return
                        val uri = (param.args.getOrNull(2) as? Intent)?.data
                        if (param.args.getOrNull(1) != Activity.RESULT_OK || uri == null) {
                            target.deliver(Result.failure(IllegalStateException("已取消文件选择"))); return
                        }
                        val resolver = owner.applicationContext.contentResolver
                        Thread({
                            val result = runCatching {
                                check(target.active()) { "页面已关闭" }
                                if (target.export != null) {
                                    resolver.openOutputStream(uri, "wt")?.use { it.write(target.export.toByteArray(Charsets.UTF_8)) }
                                        ?: error("无法写入文件")
                                    "已导出规则文件"
                                } else {
                                    resolver.openInputStream(uri)?.use { input ->
                                        val output = java.io.ByteArrayOutputStream()
                                        val buffer = ByteArray(8192)
                                        while (true) {
                                            check(target.active()) { "页面已关闭" }
                                            val n = input.read(buffer); if (n < 0) break
                                            check(output.size() + n <= KeywordReplyRuleTransfer.MAX_BYTES) { "规则文件超过 2 MiB" }
                                            output.write(buffer, 0, n)
                                        }
                                        output.toString("UTF-8")
                                    } ?: error("无法读取文件")
                                }
                            }.onFailure { HLog.e("[AeonLab:KeywordReply] 规则文件操作失败", it) }
                            Handler(Looper.getMainLooper()).post { target.deliver(result) }
                        }, "AeonLab-RuleTransfer").start()
                    }
                })
                hooked.add(type)
            }
            activity.startActivityForResult(Intent(if (session.export == null) Intent.ACTION_OPEN_DOCUMENT else Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = if (session.export == null) "*/*" else "application/json"
                if (session.export != null) putExtra(Intent.EXTRA_TITLE, "关键词规则-${System.currentTimeMillis()}.json")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }, session.code)
        } catch (error: Throwable) { pending = null; session.deliver(Result.failure(error)) }
    }
}

@Composable
internal fun KeywordReplyRuleTransferPage(model: KeywordReplySettingsModel, index: Int?, onChanged: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var content by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("导入会追加规则，返回规则页保存后生效。本地媒体仅保留路径，不打包文件。") }
    var session by remember { mutableStateOf<KeywordRuleDocumentPicker.Session?>(null) }
    DisposableEffect(Unit) { onDispose { session?.let(KeywordRuleDocumentPicker::cancel) } }
    fun open(export: String?) {
        var host = context
        while (host is ContextWrapper && host !is Activity) host = host.baseContext
        val activity = host as? Activity
        if (activity == null) { status = "当前页面无法打开文件管理器"; return }
        session?.let(KeywordRuleDocumentPicker::cancel)
        val next = KeywordRuleDocumentPicker.Session(export) { result ->
            result.fold({ if (export == null) { content = it; status = "已读取文件，点击导入前可检查内容" } else status = it }, { status = it.message.orEmpty() })
        }
        session = next; KeywordRuleDocumentPicker.launch(activity, next)
    }
    val scroll = MiuixScrollBehavior()
    PageScaffold(title = "规则导入导出", largeTitle = "规则导入导出", scrollBehavior = scroll,
        onBack = onBack, bottomBar = { BottomActionBar("返回", onBack) }) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 84.dp)) {
            item { SettingsCard {
                ActionRow(if (index == null) "导出全部规则" else "导出当前规则", "保存为 JSON 文件") {
                    runCatching { KeywordReplyRuleTransfer.encode(model, index) }.fold({ open(it) }, { status = it.message.orEmpty() })
                }
                InsetDivider()
                ActionRow("复制规则", "复制 JSON，便于粘贴备份") {
                    runCatching { KeywordReplyRuleTransfer.encode(model, index) }.fold({
                        (context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                            .setPrimaryClip(android.content.ClipData.newPlainText("关键词规则", it))
                        status = "规则已复制"
                    }, { status = it.message.orEmpty() })
                }
            } }
            item { SettingsCard {
                ActionRow("读取规则文件", "选择 JSON 文件，最多 2 MiB") { open(null) }
                InsetDivider()
                InputRow("规则 JSON", "可从文件读取或直接粘贴", content) { content = it }
                InsetDivider()
                ActionRow("追加导入", "保留现有规则，为导入规则生成独立标识") {
                    runCatching { KeywordReplyRuleTransfer.append(model, content) }.fold({
                        status = "已追加 $it 条规则，返回规则页保存后生效"; onChanged(); content = ""
                    }, { status = "导入失败：${it.message}" })
                }
            } }
            item { SettingsCard { ActionRow(status, "") {} } }
        }
    }
}
