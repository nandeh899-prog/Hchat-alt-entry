package com.aeonlab.toolkit.hooks.items.scheduledtask

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.aeonlab.toolkit.hooks.items.conversationgroup.ConversationGroupFileRequest
import com.aeonlab.toolkit.hooks.items.conversationgroup.ConversationGroupFileResultHooks
import com.aeonlab.toolkit.hooks.items.conversationgroup.ConversationGroupStore
import com.aeonlab.toolkit.utils.HLog
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

object ScheduledTaskConfigBridge {
    private const val TAG = "[AeonLab:ScheduledTask]"
    private const val MAX_IMPORT_BYTES = 8 * 1024 * 1024
    private const val REQUEST_CODE_START = 0x7610
    private const val REQUEST_CODE_END = 0x76ff
    private val nextRequestCode = AtomicInteger(REQUEST_CODE_START)
    private val pending = ConcurrentHashMap<Int, Pending>()
    private val requests = ConcurrentHashMap<Int, ConversationGroupFileRequest<ScheduledConfigResult>>()
    private val hooks = ConversationGroupFileResultHooks(::onResult)

    fun launchExport(activity: Activity, json: String, callback: (ScheduledConfigResult) -> Unit) {
        val fileName = "AeonLab_scheduled_tasks_" +
            SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".json"
        launch(activity, Operation.Export(json), Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, fileName)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }.preferSystemDocumentsUi(activity), callback)
    }

    fun launchImport(activity: Activity, callback: (ScheduledConfigResult) -> Unit) {
        launch(activity, Operation.Import(ConversationGroupStore.accountKey()), Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }.preferSystemDocumentsUi(activity), callback) {
            Intent.createChooser(Intent(Intent.ACTION_GET_CONTENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }, "选择定时任务文件")
        }
    }

    @Synchronized
    private fun launch(
        activity: Activity,
        operation: Operation,
        intent: Intent,
        callback: (ScheduledConfigResult) -> Unit,
        fallback: (() -> Intent)? = null
    ) {
        if (activity.isFinishing || activity.isDestroyed) return
        if (!hooks.ensure(activity.javaClass)) {
            cancelAll()
            callback(ScheduledConfigResult("无法接收文件选择结果"))
            return
        }
        val requestCode = allocateRequestCode()
        val request = ConversationGroupFileRequest.create(activity, callback) {
            pending.remove(requestCode)
            requests.remove(requestCode)
        }
        if (request == null) {
            callback(ScheduledConfigResult("定时任务文件任务较多，请稍后重试"))
            return
        }
        requests[requestCode] = request
        pending[requestCode] = Pending(request, operation)
        runCatching { activity.startActivityForResult(intent, requestCode) }.onFailure { firstError ->
            val fallbackIntent = runCatching { fallback?.invoke() }.getOrNull()
            val secondError = if (fallbackIntent == null) firstError
                else runCatching { activity.startActivityForResult(fallbackIntent, requestCode) }.exceptionOrNull()
            if (secondError != null) {
                pending.remove(requestCode)
                request.deliver(ScheduledConfigResult("当前系统不支持选择文件"))
                HLog.e("$TAG 启动文档选择器失败: ${secondError.message}", secondError)
            }
        }
    }

    @Synchronized
    fun cancelAll() {
        requests.values.toList().forEach { it.cancel() }
        pending.clear()
        hooks.clear()
    }

    private fun allocateRequestCode(): Int {
        repeat(REQUEST_CODE_END - REQUEST_CODE_START + 1) {
            val candidate = nextRequestCode.updateAndGet { current ->
                if (current >= REQUEST_CODE_END) REQUEST_CODE_START else current + 1
            }
            if (!requests.containsKey(candidate)) return candidate
        }
        error("文件选择请求已满")
    }

    private fun onResult(activity: Activity, code: Int, resultCode: Int, data: Intent?) {
        val value = pending[code] ?: return
        val request = value.request
        if (request.activity.get() !== activity || !pending.remove(code, value)) return
        val uri = data?.data
        if (resultCode != Activity.RESULT_OK || uri == null) {
            request.deliver(ScheduledConfigResult(""))
            return
        }
        val context = activity.applicationContext
        val operation = value.operation
        request.execute(
            task = { canceled -> process(context, operation, uri, canceled) },
            failure = { error ->
                HLog.e("$TAG 处理定时任务文件失败: ${error.message}", error)
                ScheduledConfigResult(error.message ?: "处理定时任务文件失败")
            }
        )
    }

    private fun process(context: Context, operation: Operation, uri: android.net.Uri, canceled: AtomicBoolean): ScheduledConfigResult {
        checkActive(canceled)
        return when (operation) {
            is Operation.Export -> {
                context.contentResolver.openOutputStream(uri, "wt")?.use { output ->
                    checkActive(canceled)
                    output.write(operation.json.toByteArray(Charsets.UTF_8))
                } ?: error("无法写入所选文件")
                checkActive(canceled)
                ScheduledConfigResult("定时任务已导出")
            }
            is Operation.Import -> {
                val json = readText(context, uri, canceled)
                checkActive(canceled)
                require(operation.account == ConversationGroupStore.accountKey()) { "账号已切换，请重新导入" }
                val array = org.json.JSONArray(json)
                require(array.length() in 1..1000) { "任务数量必须为 1 至 1000" }
                val ids = HashSet<String>()
                for (index in 0 until array.length()) {
                    val obj = array.getJSONObject(index)
                    require(obj.getString("id").isNotBlank() && ids.add(obj.getString("id"))) { "任务标识为空或重复" }
                    require(ScheduledTaskSettings.targetTypeIsValid(obj.optInt("targetType", 0))) { "任务目标类型无效" }
                }
                val tasks = ScheduledTaskSettings.parseTasks(json)
                require(tasks.size == array.length()) { "任务配置不完整" }
                require(tasks.all { ScheduledTaskSettings.normalizedPlanTimes(it).isNotEmpty() }) { "任务缺少计划时间" }
                checkActive(canceled)
                ScheduledConfigResult("已读取 ${tasks.size} 个任务，导入后默认停用", tasks, operation.account)
            }
        }
    }

    private fun checkActive(canceled: AtomicBoolean) {
        if (canceled.get()) throw java.util.concurrent.CancellationException()
    }

    private fun readText(context: Context, uri: android.net.Uri, canceled: AtomicBoolean): String {
        return context.contentResolver.openInputStream(uri)?.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                checkActive(canceled)
                val count = input.read(buffer)
                checkActive(canceled)
                if (count < 0) break
                total += count
                require(total <= MAX_IMPORT_BYTES) { "定时任务文件不能超过 8 MB" }
                output.write(buffer, 0, count)
            }
            output.toString(Charsets.UTF_8.name())
        } ?: error("无法读取所选文件")
    }

    private fun Intent.preferSystemDocumentsUi(context: Context): Intent {
        for (packageName in listOf("com.google.android.documentsui", "com.android.documentsui")) {
            val copy = Intent(this).setPackage(packageName)
            if (runCatching { context.packageManager.queryIntentActivities(copy, 0) }.getOrDefault(emptyList()).isNotEmpty()) {
                setPackage(packageName)
                break
            }
        }
        return this
    }

    private data class Pending(val request: ConversationGroupFileRequest<ScheduledConfigResult>, val operation: Operation)
    private sealed class Operation {
        data class Export(val json: String) : Operation()
        data class Import(val account: String) : Operation()
    }
}

data class ScheduledConfigResult(
    val message: String,
    val tasks: List<ScheduledTaskItem>? = null,
    val account: String? = null
)
