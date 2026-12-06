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
    val pending = ScheduledTaskSettings.newDraft().copy(id = "running")
    val another = pending.copy(id = "other")
    val running = pending.copy(status = ScheduledTaskSettings.STATUS_RUNNING)
    val merged = ScheduledTaskSettings.mergeTaskEdits(listOf(pending, another), listOf(pending, another.copy(remark = "edited")), listOf(running, another))
    verify(merged.single { it.id == "running" }.status == ScheduledTaskSettings.STATUS_RUNNING)
    verify(merged.single { it.id == "other" }.remark == "edited")
    verify(ScheduledTaskSettings.mergeTaskEdits(listOf(pending, another), listOf(pending), listOf(another)).isEmpty())
    val clock = java.util.Calendar.getInstance().apply {
        set(2026, 11, 5, 10, 0, 0); set(java.util.Calendar.MILLISECOND, 0)
    }
    val now = clock.timeInMillis
    val futureDate = (clock.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_MONTH, 10); set(java.util.Calendar.HOUR_OF_DAY, 11) }.timeInMillis
    val todayEleven = (clock.clone() as java.util.Calendar).apply { set(java.util.Calendar.HOUR_OF_DAY, 11) }.timeInMillis
    verify(ScheduledTaskSettings.resolveEditedPlanTime(futureDate, 1, emptySet(), now) == todayEleven)
    verify(ScheduledTaskSettings.resolveEditedPlanTime(futureDate, 0, emptySet(), now) == futureDate)
    val pastHour = (clock.clone() as java.util.Calendar).apply { set(java.util.Calendar.HOUR_OF_DAY, 9) }.timeInMillis
    val tomorrowNine = (clock.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_MONTH, 1); set(java.util.Calendar.HOUR_OF_DAY, 9) }.timeInMillis
    verify(ScheduledTaskSettings.resolveEditedPlanTime(pastHour, 1, emptySet(), now) == tomorrowNine)
    val nextMonday = (clock.clone() as java.util.Calendar).apply { add(java.util.Calendar.DAY_OF_MONTH, 2); set(java.util.Calendar.HOUR_OF_DAY, 11) }.timeInMillis
    verify(ScheduledTaskSettings.resolveEditedPlanTime(futureDate, 2, setOf(java.util.Calendar.MONDAY), now) == nextMonday)
    val picture = "https://img.doutupk.com/production/uploads/image/2026/test.gif"
    val html = """<img class="img-responsive image_dtb" src="$picture" alt="开心"><img class="image_dtb" src="$picture"><img class="image_dtb" src="https://evil.example/x.gif"><a href="?page=2">下一页</a>"""
    val page = ScheduledEmojiSource.parse(html, 1)
    verify(page.items.size == 1 && page.items.single().title == "开心")
    verify(page.hasNext && !ScheduledEmojiSource.parse(html, 2).hasNext)
    verify(ScheduledEmojiSource.parse("<html>empty</html>", 1).items.isEmpty())
    verify(ScheduledEmojiSource.imageUrl("//img.doutupk.com/production/uploads/image/a.gif")?.startsWith("https://") == true)
    verify(ScheduledEmojiSource.imageUrl("https://img.doutupk.com.evil.example/production/uploads/image/a.gif") == null)
    verify(ScheduledEmojiSource.imageUrl("https://user@img.doutupk.com/production/uploads/image/a.gif") == null)
    verify(ScheduledEmojiSource.imageUrl("https://img.doutupk.com/not-image") == null)
    verify(ScheduledEmojiSource.imageUrl("file:///production/uploads/image/a.gif") == null)
    verify(runCatching { ScheduledEmojiSource.searchUrl("", 1) }.isFailure)
    verify(runCatching { ScheduledEmojiSource.searchUrl("开心", 101) }.isFailure)
    verify(ScheduledEmojiSource.searchUrl("开心", 2).contains("page=2"))
    verify(runCatching { ScheduledEmojiSource.search("开心", 1) { true } }.exceptionOrNull() is InterruptedException)
    verify(ScheduledNetworkContent.emojiExtension("GIF89a".toByteArray()) == ".gif")
    verify(ScheduledNetworkContent.emojiExtension(byteArrayOf(-119,80,78,71,13,10,26,10)) == ".png")
    verify(ScheduledNetworkContent.emojiExtension(byteArrayOf(-1,-40,-1)) == ".jpg")
    verify(ScheduledNetworkContent.emojiExtension("RIFF1234WEBP".toByteArray()) == ".webp")
    verify(ScheduledNetworkContent.emojiExtension("<html>".toByteArray()) == null)
    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    server.createContext("/text") { exchange ->
        val data = """{"data":[{"text":"resolved"}]}""".toByteArray()
        exchange.sendResponseHeaders(200, data.size.toLong())
        exchange.responseBody.use { it.write(data) }
    }
    server.createContext("/emoji") { exchange ->
        val data = "GIF89a-test-data".toByteArray()
        exchange.sendResponseHeaders(200, data.size.toLong())
        exchange.responseBody.use { it.write(data) }
    }
    server.createContext("/media") { exchange ->
        val data = byteArrayOf(1, 2, 3)
        exchange.sendResponseHeaders(200, 3)
        exchange.responseBody.use { it.write(data) }
    }
    server.createContext("/redirect") { exchange ->
        exchange.responseHeaders.add("Location", "/text")
        exchange.sendResponseHeaders(302, -1)
        exchange.close()
    }
    server.createContext("/ua") { exchange ->
        val ok = exchange.requestHeaders.getFirst("User-Agent") == "Mozilla/5.0"
        val data = (if (ok) "ua-ok" else "blocked").toByteArray()
        exchange.sendResponseHeaders(if (ok) 200 else 403, data.size.toLong())
        exchange.responseBody.use { it.write(data) }
    }
    server.createContext("/loop") { exchange ->
        exchange.responseHeaders.add("Location", "/loop")
        exchange.sendResponseHeaders(302, -1)
        exchange.close()
    }
    server.createContext("/post302") { exchange ->
        exchange.requestBody.close()
        exchange.responseHeaders.add("Location", "/method")
        exchange.sendResponseHeaders(302, -1)
        exchange.close()
    }
    server.createContext("/post307") { exchange ->
        exchange.requestBody.close()
        exchange.responseHeaders.add("Location", "/method")
        exchange.sendResponseHeaders(307, -1)
        exchange.close()
    }
    server.createContext("/method") { exchange ->
        val data = (exchange.requestMethod + ":" + exchange.requestBody.bufferedReader().readText()).toByteArray()
        exchange.sendResponseHeaders(200, data.size.toLong())
        exchange.responseBody.use { it.write(data) }
    }
    server.start()
    val directory = kotlin.io.path.createTempDirectory("scheduled-regression").toFile()
    try {
        val base = "http://127.0.0.1:\${server.address.port}"
        val resolved = ScheduledNetworkContent.resolve(network.copy(value = base + "/text", method = "GET"), directory) { false }
        verify(resolved.type == 0 && resolved.value == "resolved")
        verify(ScheduledNetworkContent.resolve(network.copy(value = base + "/redirect", method = "GET"), directory) { false }.value == "resolved")
        verify(ScheduledNetworkContent.resolve(network.copy(value = base + "/ua", method = "GET", jsonPath = ""), directory) { false }.value == "ua-ok")
        verify(ScheduledNetworkContent.resolve(network.copy(value = base + "/post302", jsonPath = ""), directory) { false }.value == "GET:")
        verify(ScheduledNetworkContent.resolve(network.copy(value = base + "/post307", jsonPath = ""), directory) { false }.value == "POST:" + network.postBody)
        verify(runCatching { ScheduledNetworkContent.resolve(network.copy(value = base + "/loop", backupUrls = emptyList()), directory) { false } }.exceptionOrNull()?.cause?.message?.contains("循环跳转") == true)
        val backup = ScheduledNetworkContent.resolve(network.copy(value = "invalid://source", method = "GET", backupUrls = listOf(base + "/text")), directory) { false }
        verify(backup.value == "resolved")
        val media = ScheduledNetworkContent.resolve(ScheduledTaskContentItem(10, base + "/media"), directory) { false }
        verify(media.type == 1 && File(media.value).readBytes().contentEquals(byteArrayOf(1, 2, 3)))
        val emoji = ScheduledNetworkContent.resolve(ScheduledTaskContentItem(13, base + "/emoji"), directory) { false }
        verify(emoji.type == 4 && emoji.value.endsWith(".gif") && File(emoji.value).readText() == "GIF89a-test-data")
        verify(runCatching { ScheduledNetworkContent.resolve(ScheduledTaskContentItem(13, base + "/media"), directory) { false } }.exceptionOrNull()?.cause?.message?.contains("图片直链") == true)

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
    source + 'hooks/items/scheduledtask/ScheduledEmojiSource.kt',
    'scripts/tests/message_block/AndroidContext.kt', storage, regression]);
run(['--add-modules', 'jdk.httpserver', '-cp', [artifact, stdlib, json].join(path.delimiter),
    'com.aeonlab.toolkit.hooks.items.scheduledtask.ScheduledRegressionKt']);
`;
vm.runInNewContext(prefix + suffix, {require, __dirname, process, console}, {filename: __filename});
