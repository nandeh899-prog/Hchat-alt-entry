const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const root = path.resolve(__dirname, '..');
const original = fs.readFileSync(path.join(__dirname, 'run_message_block_tests.cjs'), 'utf8');
const prefix = original.slice(0, original.indexOf("const source = "));
const suffix = `
const source = 'app/src/main/java/com/aeonlab/toolkit/';
const storage = path.join(output, 'MemoryStorage.kt');
fs.writeFileSync(storage, fs.readFileSync(path.join(root, 'scripts/tests/message_block/MemoryStorage.kt'), 'utf8').replace('fun commit(): Boolean', 'fun apply() { commit() }\\n        fun commit(): Boolean'));
const regression = path.join(output, 'ScheduledRegression.kt');
fs.writeFileSync(regression, ${JSON.stringify(`package com.aeonlab.toolkit.hooks.items.scheduledtask

import java.io.File
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress

fun main() {
    var count = 0
    fun verify(value: Boolean) { check(value) { "assertion \${count + 1}" }; count++ }
    val legacy = ScheduledTaskSettings.parseTasks("""[{"id":"old","planTime":123456,"type":0,"content":"hello"}]""").single()
    verify(legacy.enabled && legacy.timeoutWindowMinutes == 30 && !legacy.notifyResult)
    val network = ScheduledTaskContentItem(9, "https://example.com", "POST", """{"x":1}""", "data[0].text", listOf("https://backup.example.com"))
    val task = ScheduledTaskSettings.newDraft().copy(
        targetType = ScheduledTaskSettings.TARGET_CLEAN, targetIds = listOf("alice", "alice"),
        items = listOf(network), enabled = false, timeoutWindowMinutes = 90,
        cleanAll = true, deleteConversation = true, notifyResult = true, notifyOnlyFailure = false
    )
    val restored = ScheduledTaskSettings.parseTasks(ScheduledTaskSettings.encodeTasks(listOf(task))).single()
    verify(restored.items.single() == network)
    verify(!restored.enabled && restored.timeoutWindowMinutes == 90)
    verify(restored.cleanAll && restored.deleteConversation && restored.notifyResult && !restored.notifyOnlyFailure)
    verify(ScheduledTaskSettings.normalizeForSave(task).targetIds == listOf("alice"))
    verify(ScheduledTaskSettings.normalizeForSave(task.copy(targetType = 3)).targetIds.isEmpty())
    verify(ScheduledTaskSettings.momentsValidationError(task) == null)
    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    server.createContext("/text") { exchange ->
        val data = """{"data":[{"text":"resolved"}]}""".toByteArray()
        exchange.sendResponseHeaders(200, data.size.toLong())
        exchange.responseBody.use { it.write(data) }
    }
    server.createContext("/media") { exchange ->
        val data = byteArrayOf(1, 2, 3)
        exchange.sendResponseHeaders(200, 3)
        exchange.responseBody.use { it.write(data) }
    }
    server.start()
    val directory = kotlin.io.path.createTempDirectory("scheduled-regression").toFile()
    try {
        val base = "http://127.0.0.1:\${server.address.port}"
        val resolved = ScheduledNetworkContent.resolve(network.copy(value = base + "/text", method = "GET"), directory) { false }
        verify(resolved.type == 0 && resolved.value == "resolved")
        val backup = ScheduledNetworkContent.resolve(network.copy(value = "invalid://source", method = "GET", backupUrls = listOf(base + "/text")), directory) { false }
        verify(backup.value == "resolved")
        val media = ScheduledNetworkContent.resolve(ScheduledTaskContentItem(10, base + "/media"), directory) { false }
        verify(media.type == 1 && File(media.value).readBytes().contentEquals(byteArrayOf(1, 2, 3)))
        verify(runCatching { ScheduledNetworkContent.resolve(network, directory) { true } }.exceptionOrNull() is InterruptedException)
    } finally {
        server.stop(0)
        directory.deleteRecursively()
    }
    println("Scheduled tasks: $count assertions passed")
}
`)} );
run(['-Xmx256m', '-cp', compiler.join(path.delimiter), 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler',
    '-no-stdlib', '-no-reflect', '-classpath', [stdlib, json].join(path.delimiter), '-d', artifact,
    source + 'hooks/items/scheduledtask/ScheduledTaskSettings.kt',
    source + 'hooks/items/scheduledtask/ScheduledNetworkContent.kt',
    'scripts/tests/message_block/AndroidContext.kt', storage, regression]);
run(['--add-modules', 'jdk.httpserver', '-cp', [artifact, stdlib, json].join(path.delimiter),
    'com.aeonlab.toolkit.hooks.items.scheduledtask.ScheduledRegressionKt']);
`;
vm.runInNewContext(prefix + suffix, {require, __dirname, process, console}, {filename: __filename});
