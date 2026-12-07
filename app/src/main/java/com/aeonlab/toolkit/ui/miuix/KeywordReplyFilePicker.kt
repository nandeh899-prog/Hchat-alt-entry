package com.aeonlab.toolkit.ui.miuix

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.padding
import com.aeonlab.toolkit.preferences.AeonLabStorage
import com.aeonlab.toolkit.utils.HLog
import com.aeonlab.toolkit.xposed.compat.XC_MethodHook
import com.aeonlab.toolkit.xposed.compat.XposedBridge
import java.io.File
import java.util.UUID
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior

/** 系统单文件选择。Session 持有回调直到交付或退出，取消后的副本立即删除。 */
internal object KeywordReplyFilePicker {
    private val nextRequest = java.util.concurrent.atomic.AtomicInteger(49173)
    private val hooked = HashSet<Class<*>>()
    private var pending: Session? = null
    class Session(callback: (Result<String>) -> Unit) {
        val requestCode = nextRequest.getAndIncrement()
        private var callback: ((Result<String>) -> Unit)? = callback
        @Synchronized fun active() = callback != null
        @Synchronized fun cancel() { callback = null }
        @Synchronized fun deliver(result: Result<String>) {
            val receiver = callback
            callback = null
            if (receiver == null) result.getOrNull()?.let { File(it).delete() }
            else receiver(result)
        }
    }
    @Synchronized fun cancel(session: Session) {
        session.cancel()
        if (pending === session) pending = null
    }
    @Synchronized fun launch(activity: Activity, session: Session) {
        pending?.cancel()
        pending = session
        try {
            check(session.requestCode <= 65534) { "文件选择次数过多，请重新进入微信后再试" }
            for (type in listOf(activity.javaClass, Activity::class.java)) {
                if (type in hooked) continue
                XposedBridge.hookAllMethods(type, "onActivityResult", object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val code = param.args.getOrNull(0) as? Int ?: return
                        val owner = param.thisObject as? Activity ?: return
                        val target = synchronized(KeywordReplyFilePicker) {
                            pending?.takeIf { it.requestCode == code }?.also { pending = null }
                        } ?: return
                        val data = param.args.getOrNull(2) as? Intent
                        val uri = data?.data
                        if (param.args.getOrNull(1) != Activity.RESULT_OK || uri == null) {
                            target.deliver(Result.failure(IllegalStateException("未选择文件")))
                            return
                        }
                        val context = owner.applicationContext
                        Thread({
                            var output: File? = null
                            val result = runCatching {
                                check(target.active()) { "选择已取消" }
                                val directory = File(AeonLabStorage.storageDir(context), "keyword_reply_native/media").apply { mkdirs() }
                                // 保留后缀供微信媒体接口识别；名称不使用外部提供的路径片段。
                                val displayName = context.contentResolver.query(uri,
                                    arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                                    if (cursor.moveToFirst()) cursor.getString(0) else null
                                }.orEmpty()
                                val suffix = displayName.substringAfterLast('.', "")
                                    .takeIf { it.matches(Regex("[A-Za-z0-9]{1,10}")) }?.let { ".$it" }.orEmpty()
                                val file = File(directory, UUID.randomUUID().toString() + suffix)
                                output = file
                                context.contentResolver.openInputStream(uri)?.use { input ->
                                    file.outputStream().use { sink ->
                                        val bytes = ByteArray(32768)
                                        while (true) {
                                            check(target.active()) { "选择已取消" }
                                            val count = input.read(bytes)
                                            if (count < 0) break
                                            sink.write(bytes, 0, count)
                                        }
                                    }
                                } ?: error("无法读取所选文件")
                                check(file.length() > 0) { "所选文件为空" }
                                file.absolutePath
                            }.onFailure { output?.delete(); HLog.e("[AeonLab:KeywordReply] 文件导入失败", it) }
                            Handler(Looper.getMainLooper()).post { target.deliver(result) }
                        }, "AeonLab-Keyword-File").start()
                    }
                })
                hooked.add(type)
            }
            activity.startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }, session.requestCode)
        } catch (error: Throwable) {
            pending = null
            HLog.e("[AeonLab:KeywordReply] 系统文件选择失败", error)
            session.deliver(Result.failure(error))
        }
    }
}

@Composable
internal fun KeywordReplyFilePickerPage(context: Context, onBack: () -> Unit, onPicked: (String) -> Unit) {
    val callback by rememberUpdatedState(onPicked)
    var status by remember { mutableStateOf("通过系统文件管理器选择，返回后统一保存配置") }
    var session by remember { mutableStateOf<KeywordReplyFilePicker.Session?>(null) }
    DisposableEffect(Unit) { onDispose { session?.let(KeywordReplyFilePicker::cancel) } }
    val scroll = MiuixScrollBehavior()
    PageScaffold(title = "选择回复文件", largeTitle = "选择回复文件", scrollBehavior = scroll,
        onBack = onBack, bottomBar = { BottomActionBar("返回", onBack) }) { padding ->
        androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(padding)) {
            SettingsCard { ActionRow("打开系统文件管理器", status) {
                var host: Context = context
                while (host is ContextWrapper && host !is Activity) host = host.baseContext
                val activity = host as? Activity
                if (activity == null) status = "当前页面无法打开文件管理器"
                else {
                    session?.let(KeywordReplyFilePicker::cancel)
                    val next = KeywordReplyFilePicker.Session { result ->
                        result.fold({ callback(it); status = "已导入文件，可返回编辑页" }, { status = it.message.orEmpty() })
                    }
                    session = next
                    KeywordReplyFilePicker.launch(activity, next)
                }
            } }
        }
    }
}
