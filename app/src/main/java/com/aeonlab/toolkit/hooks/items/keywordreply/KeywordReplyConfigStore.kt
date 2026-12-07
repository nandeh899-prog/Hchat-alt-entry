package com.aeonlab.toolkit.hooks.items.keywordreply

import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import java.util.Properties

/**
 * 原生编辑配置与迁移候选分离：迁移候选只读，编辑结果写入 config.json。
 * 修订号用于阻止两个设置页面互相覆盖；旧快照永不回写。
 */
internal class KeywordReplyConfigStore(private val directory: File) {
    data class Document(val revision: Long, val snapshot: JSONObject)

    fun load(): Document? = locked { read() }

    /** 仅首次创建时导入候选；之后旧配置变化不再覆盖原生编辑结果。 */
    fun initialize(candidate: JSONObject? = null): Document = locked {
        read() ?: run {
            val snapshot = copy(candidate ?: KeywordReplyLegacyConfig.convert(Properties()))
            validate(snapshot)
            write(0, snapshot)
            Document(0, copy(snapshot))
        }
    }

    fun save(expectedRevision: Long, candidate: JSONObject): Document = locked {
        val current = read() ?: error("原生配置尚未初始化")
        check(current.revision == expectedRevision) { "配置已被其他页面更新，请重新载入后编辑" }
        check(current.revision < Long.MAX_VALUE) { "配置修订号已达到上限" }
        val snapshot = copy(candidate)
        validate(snapshot)
        // 编辑配置本身不能授予发送权限，激活仍由运行端重新核对。
        snapshot.put("activationReady", false)
        val revision = current.revision + 1
        write(revision, snapshot)
        Document(revision, copy(snapshot))
    }

    private fun read(): Document? {
        val target = File(directory, "config.json")
        if (!target.exists()) return null
        check(target.isFile) { "原生配置路径不是文件" }
        val envelope = JSONObject(readBounded(target).toString(Charsets.UTF_8))
        check(envelope.getInt("storeVersion") == STORE_VERSION) { "原生配置存储版本不受支持" }
        val revision = envelope.getLong("revision")
        check(revision >= 0) { "原生配置修订号无效" }
        val snapshot = envelope.getJSONObject("snapshot")
        validate(snapshot)
        return Document(revision, snapshot)
    }

    private fun validate(snapshot: JSONObject) {
        check(snapshot.getInt("version") == KeywordReplyLegacyConfig.VERSION) { "配置版本不受支持" }
        snapshot.getJSONObject("raw")
        snapshot.getJSONObject("aiProfiles")
        val rules = snapshot.getJSONArray("rules")
        val ids = HashSet<String>()
        for (index in 0 until rules.length()) {
            val rule = rules.getJSONObject(index)
            val id = rule.getString("id")
            check(id.isNotBlank() && ids.add(id)) { "规则标识缺失或重复" }
            val steps = rule.getJSONArray("steps")
            val stepIds = HashSet<String>()
            for (stepIndex in 0 until steps.length()) {
                val step = steps.getJSONObject(stepIndex)
                val stepId = step.getString("id")
                check(stepId.isNotBlank() && stepIds.add(stepId)) { "回复步骤标识缺失或重复" }
                step.getString("legacyType")
                step.getString("content")
            }
        }
    }

    private fun write(revision: Long, snapshot: JSONObject) {
        snapshot.put("activationReady", false)
        val bytes = JSONObject().put("storeVersion", STORE_VERSION).put("revision", revision)
            .put("snapshot", snapshot).toString(2).toByteArray(Charsets.UTF_8)
        check(bytes.size <= MAX_BYTES) { "原生配置超过 8 MiB，未保存" }
        check(directory.isDirectory || directory.mkdirs()) { "无法创建原生配置目录" }
        val temporary = File.createTempFile(".config-", ".tmp", directory)
        try {
            FileOutputStream(temporary).use { output ->
                output.write(bytes)
                output.fd.sync()
            }
            check(temporary.renameTo(File(directory, "config.json"))) { "原子提交原生配置失败" }
        } finally {
            temporary.delete()
        }
    }

    private fun readBounded(file: File): ByteArray {
        check(file.length() <= MAX_BYTES) { "原生配置超过 8 MiB，未读取" }
        return file.inputStream().use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                check(output.size().toLong() + count <= MAX_BYTES) { "原生配置超过 8 MiB，未读取" }
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
    }

    private fun <T> locked(block: () -> T): T {
        check(directory.isDirectory || directory.mkdirs()) { "无法创建原生配置目录" }
        val lock = File(directory, "config.lock")
        FileChannel.open(lock.toPath(), StandardOpenOption.CREATE, StandardOpenOption.WRITE).use { channel ->
            channel.lock().use { return block() }
        }
    }

    private fun copy(source: JSONObject) = JSONObject(source.toString())

    companion object {
        const val STORE_VERSION = 1
        private const val MAX_BYTES = 8 * 1024 * 1024
    }
}
