package com.aeonlab.toolkit.hooks.items.keywordreply

import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import java.security.MessageDigest
import java.util.Properties

/** 私有目录内的迁移候选存储。提交文件本身是完成标记，失败不触碰旧配置。 */
internal object KeywordReplyConfigMigration {
    data class Snapshot(val file: File, val sourceSha256: String, val rules: Int, val issues: Int)
    private const val MAX_SOURCE_BYTES = 8L * 1024L * 1024L

    @Synchronized
    fun prepare(legacyDirectory: File, destination: File, sourceLock: File? = null): Result<Snapshot?> = runCatching {
        if (sourceLock == null) return@runCatching prepareLocked(legacyDirectory, destination)
        // 运行端传入 ScriptPluginBridge 使用的同一路径，避免读到写入中的半份 Properties。
        check(sourceLock.parentFile?.let { it.isDirectory || it.mkdirs() } == true) { "无法创建源配置锁目录" }
        FileChannel.open(sourceLock.toPath(), StandardOpenOption.CREATE, StandardOpenOption.WRITE).use { channel ->
            channel.lock().use { prepareLocked(legacyDirectory, destination) }
        }
    }

    private fun prepareLocked(legacyDirectory: File, destination: File): Snapshot? {
        val source = File(legacyDirectory, "config.prop")
        if (!source.isFile) return null
        check(destination.isDirectory || destination.mkdirs()) { "无法创建原生配置目录" }
        val lock = File(destination, "migration.lock")
        FileChannel.open(lock.toPath(), StandardOpenOption.CREATE, StandardOpenOption.WRITE).use { channel ->
            channel.lock().use {
                val bytes = readSource(source)
                val digest = sha256(bytes)
                val target = File(destination, "legacy-v${KeywordReplyLegacyConfig.VERSION}-$digest.json")
                if (target.isFile) {
                    val existing = JSONObject(target.readText(Charsets.UTF_8))
                    check(existing.getString("sourceSha256") == digest) { "迁移快照指纹不一致" }
                    check(existing.getInt("version") == KeywordReplyLegacyConfig.VERSION) { "迁移快照版本不一致" }
                    check(File(destination, "config-$digest.prop").let { it.isFile && sha256(readSource(it)) == digest }) {
                        "旧配置备份缺失或校验失败"
                    }
                    check(sha256(readSource(source)) == digest) { "迁移期间旧配置发生变化，请重试" }
                    return snapshot(target, existing)
                }
                val properties = Properties().apply {
                    bytes.toString(Charsets.UTF_8).reader().use { load(it) }
                }
                val converted = KeywordReplyLegacyConfig.convert(properties)
                converted.put("sourceSha256", digest)
                // 保留精确原件，内容寻址避免重复导入或覆盖之前的备份。
                val backup = File(destination, "config-$digest.prop")
                if (backup.isFile) {
                    check(sha256(readSource(backup)) == digest) { "旧配置备份校验失败" }
                } else {
                    atomicWrite(backup, bytes)
                }
                check(sha256(readSource(source)) == digest) {
                    "迁移期间旧配置发生变化，请重试"
                }
                atomicWrite(target, converted.toString(2).toByteArray(Charsets.UTF_8))
                return snapshot(target, converted)
            }
        }
    }

    /** 首次读取和提交前复查都限制内存占用，避免第二次读取绕过 8 MiB 上限。 */
    private fun readSource(source: File): ByteArray {
        check(source.length() <= MAX_SOURCE_BYTES) { "旧配置超过 8 MiB，未执行迁移" }
        return source.inputStream().use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                check(output.size().toLong() + count <= MAX_SOURCE_BYTES) { "旧配置超过 8 MiB，未执行迁移" }
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
    }

    private fun snapshot(file: File, json: JSONObject) = Snapshot(
        file, json.getString("sourceSha256"), json.getJSONArray("rules").length(),
        json.getJSONArray("issues").length()
    )

    private fun atomicWrite(target: File, bytes: ByteArray) {
        val temporary = File.createTempFile(".migration-", ".tmp", target.parentFile)
        try {
            FileOutputStream(temporary).use { output ->
                output.write(bytes)
                output.fd.sync()
            }
            check(temporary.renameTo(target)) { "原子提交迁移文件失败" }
        } finally {
            temporary.delete()
        }
    }

    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) }
}
