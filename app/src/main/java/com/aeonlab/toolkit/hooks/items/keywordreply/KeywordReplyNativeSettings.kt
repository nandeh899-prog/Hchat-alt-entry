package com.aeonlab.toolkit.hooks.items.keywordreply

import android.content.Context
import com.aeonlab.toolkit.preferences.AeonLabStorage
import com.aeonlab.toolkit.utils.HLog
import org.json.JSONObject
import java.io.File

/** 仅原生编辑配置的读写入口；不启停引擎、不改写旧插件配置。IO 线程调用。 */
internal object KeywordReplyNativeSettings {
    fun load(context: Context): Result<KeywordReplyConfigStore.Document> = runCatching {
        val host = context.applicationContext ?: context
        val storage = AeonLabStorage.storageDir(host)
        val destination = File(storage, "keyword_reply_native")
        val store = KeywordReplyConfigStore(destination)
        store.load()?.let { return@runCatching it }
        val legacy = File(host.filesDir, "AeonLab/keyword_reply")
        val sourceLock = File(File(storage, "script_plugin_locks"),
            "${Integer.toHexString(legacy.absolutePath.hashCode())}.lock")
        val candidate = KeywordReplyConfigMigration.prepare(legacy, destination, sourceLock).getOrThrow()
        store.initialize(candidate?.let { JSONObject(it.file.readText(Charsets.UTF_8)) })
    }.onFailure { HLog.e("[AeonLab:KeywordReply] 原生配置载入失败", it) }

    fun save(context: Context, revision: Long, snapshot: JSONObject): Result<KeywordReplyConfigStore.Document> =
        runCatching {
            val host = context.applicationContext ?: context
            val directory = File(AeonLabStorage.storageDir(host), "keyword_reply_native")
            KeywordReplyConfigStore(directory).save(revision, snapshot)
        }.onFailure { HLog.e("[AeonLab:KeywordReply] 原生配置保存失败", it) }
}
