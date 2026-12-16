package com.aeonlab.toolkit.hooks.items.keywordreply

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.util.Properties

fun main() {
    var checks = 0
    fun verify(ok: Boolean, name: String) { check(ok) { name }; checks++ }
    val p = Properties().apply {
        setProperty("kr_rules", """[{"id":7,"keyword":"hello,你好","fullMatch":true,"coolEnable":true,"coolTime":0,"contents":[{"type":"text","content":"中文\n签名","enabled":false},{"type":"netImage","content":"https://example.test/image"},{"type":"futureType","content":"保留"}]},{"id":7,"keyword":"重复","replyType":"localAudio","replyContent":"/private/audio.mp3"}]""")
        setProperty("kr_master", "true")
        setProperty("rai_api_key", "synthetic-test-key")
        setProperty("kr_daily_20261207", "12")
        setProperty("unknown_future_key", "自定义值")
    }
    val converted = KeywordReplyLegacyConfig.convert(p)
    val rules = converted.getJSONArray("rules")
    val first = rules.getJSONObject(0)
    verify(rules.length() == 2, "rule count")
    verify(first.getBoolean("legacyWordBoundary") && first.getInt("matchType") == 0, "word boundary remains distinct from equality")
    verify(first.getLong("cooldownSeconds") == 60L, "legacy cooldown default")
    verify(first.getString("cooldownScope") == "rule", "global cooldown scope")
    verify(first.getString("selectionPolicy") == "random_one", "random single rule")
    verify(rules.getJSONObject(1).getString("id") != first.getString("id"), "duplicate IDs preserved separately")
    verify(!first.getJSONArray("steps").getJSONObject(0).getBoolean("enabled"), "disabled content retained")
    verify(first.getJSONArray("steps").getJSONObject(1).getBoolean("requiresNetwork"), "network type retained")
    verify(first.getJSONArray("steps").getJSONObject(2).getInt("mode") == -1, "unknown type not silently text")
    verify(converted.getJSONArray("issues").length() == 2, "unsupported and duplicate warnings")
    verify(converted.getJSONObject("raw").getString("unknown_future_key") == "自定义值", "unknown config retained")
    verify(converted.getJSONObject("raw").getString("kr_daily_20261207") == "12", "daily count retained")
    verify(converted.getJSONObject("raw").getString("rai_api_key") == "synthetic-test-key", "AI config retained")
    verify(!converted.getBoolean("activationReady"), "incomplete adapters never activated")
    verify(rules.getJSONObject(1).getJSONArray("steps").getJSONObject(0).getInt("mode") == 2, "old single content migrated")
    verify(runCatching { KeywordReplyLegacyConfig.convert(Properties().apply { setProperty("kr_rules", "bad-json") }) }.isFailure, "bad rule JSON rejected")
    verify(runCatching { KeywordReplyLegacyConfig.convert(Properties().apply { setProperty("kr_rules", "[123]") }) }.isFailure, "non object rule rejected")
    verify(KeywordReplyPolicy.matches(first, "hello there"), "word boundary permits longer message")
    verify(!KeywordReplyPolicy.matches(first, "helloworld"), "word boundary rejects partial word")
    verify(KeywordReplyPolicy.matches(first, "@我的 名字\u2005你好", listOf("我的 名字")), "at display name removed")
    verify(!KeywordReplyPolicy.matches(JSONObject().put("keyword", "hello").put("excludedKeywords", "spam,不要"), "hello spam world"), "excluded word blocks contains rule")
    verify(KeywordReplyPolicy.matches(JSONObject().put("keyword", "hello").put("excludedKeywords", "spam,不要"), "hello friend"), "non excluded message matches")
    verify(KeywordReplyPolicy.stripAtPrefix("@\u00A0\u2005点歌 红唇", emptyList()) == "点歌 红唇", "WeChat mention separator preserves command text")
    verify(!KeywordReplyPolicy.matches(first, ""), "empty keyword input")
    verify(!KeywordReplyPolicy.matches(JSONObject().put("keyword", ""), "hello"), "empty keyword rule does not match all")
    verify(!KeywordReplyPolicy.matches(JSONObject(first.toString()).put("enabled", false), "hello"), "disabled rule")
    verify(KeywordReplyPolicy.inTimeRange("23:00-02:00", 60), "overnight late")
    verify(KeywordReplyPolicy.inTimeRange("23:00-02:00", 1400), "overnight early")
    verify(!KeywordReplyPolicy.inTimeRange("23:00-02:00", 720), "overnight excluded")
    verify(KeywordReplyPolicy.inTimeRange("09:00-10:00", 600), "inclusive end")
    verify(!KeywordReplyPolicy.inTimeRange("25:00-26:00", 600), "invalid time fails closed")
    for (mode in 0..3) {
        val excluded = JSONObject().put("keyword", "hello").put("matchType", mode).put("excludedKeywords", "hello")
        verify(!KeywordReplyPolicy.matches(excluded, "hello"), "exclusions apply before match mode $mode")
    }
    for (name in listOf("可儿", "我的 名字", "\u00a0       \u00a0")) {
        verify(KeywordReplyPolicy.stripAtPrefix("@$name\u2005语音点歌人间烟火", emptyList()) == "语音点歌人间烟火", "mention preserves full song command")
    }
    verify(KeywordReplyPolicy.stripAtPrefix("@可儿 点歌人间烟火", emptyList()) == "点歌人间烟火", "ordinary space mention delimiter")
    verify(KeywordReplyPolicy.stripAtPrefix("@可儿", emptyList()) == "@可儿", "delimiter required for unknown mention")
    val input = KeywordReplyPolicy.Input("self", "friend", "friend", "hello", false, false, false, false, true, "", 720, 0)
    fun deny() = KeywordReplyPolicy.deny(p, input)
    verify(deny() == null, "normal friend allowed")
    verify(KeywordReplyPolicy.deny(p, input.copy(account = "")) == KeywordReplyPolicy.Denied.ACCOUNT, "unknown account fails closed")
    verify(KeywordReplyPolicy.deny(p, input.copy(sender = "self")) == KeywordReplyPolicy.Denied.TARGET, "self ignored")
    verify(KeywordReplyPolicy.deny(p, input.copy(friend = null)) == KeywordReplyPolicy.Denied.NON_FRIEND, "unknown friendship fails closed")
    p.setProperty("kr_bg_only", "true")
    verify(KeywordReplyPolicy.deny(p, input.copy(foreground = null)) == KeywordReplyPolicy.Denied.FOREGROUND, "unknown foreground fails closed")
    verify(KeywordReplyPolicy.deny(p, input.copy(foreground = true)) == KeywordReplyPolicy.Denied.FOREGROUND, "foreground gate")
    p.setProperty("kr_bg_only", "false")
    p.setProperty("kr_pc_cancel", "true")
    verify(KeywordReplyPolicy.deny(p, input.copy(source = "<pcsource>1</pcsource>")) == KeywordReplyPolicy.Denied.PC_SOURCE, "pc gate")
    verify(KeywordReplyPolicy.deny(p, input.copy(source = "topic")) == null, "pc substring false positive avoided")
    p.setProperty("kr_wl_mode", "include"); p.setProperty("kr_wl_friends", "other")
    verify(deny() == KeywordReplyPolicy.Denied.PERMISSION, "include nonmember")
    p.setProperty("kr_wl_friends", "friend")
    verify(deny() == null, "include member")
    p.setProperty("kr_wl_mode", "exclude")
    verify(deny() == KeywordReplyPolicy.Denied.PERMISSION, "exclude member")
    p.remove("kr_wl_friends")
    p.setProperty("kr_max_enable", "true"); p.setProperty("kr_max_daily", "12")
    verify(KeywordReplyPolicy.deny(p, input.copy(dailyCount = 12)) == KeywordReplyPolicy.Denied.DAILY, "daily gate")
    p.setProperty("kr_group_at_only", "true")
    verify(KeywordReplyPolicy.deny(p, input.copy(group = true)) == KeywordReplyPolicy.Denied.AT_REQUIRED, "group at gate")
    verify(KeywordReplyPolicy.deny(p, input.copy(group = true, atMe = true)) == null, "group at allowed")
    verify(KeywordReplyPolicy.deny(p, input.copy(group = true, atAll = true)) == KeywordReplyPolicy.Denied.AT_REQUIRED, "at all does not bypass actual at me")
    p.setProperty("kr_group_at_only", "false")
    verify(KeywordReplyPolicy.deny(p, input.copy(group = true)) == null, "disabled at gate permits unmentioned group message")
    p.setProperty("kr_delay_enable", "true"); p.setProperty("kr_delay_range", "100-99999999")
    verify(KeywordReplyPolicy.delayRange(p) == 100L..600000L, "bounded delay")
    val root = Files.createTempDirectory("keyword-migration-").toFile()
    try {
        val legacy = File(root, "legacy").apply { mkdirs() }
        val destination = File(root, "native")
        verify(KeywordReplyConfigMigration.prepare(legacy, destination).getOrThrow() == null, "missing file no-op")
        val source = File(legacy, "config.prop")
        source.writer(Charsets.UTF_8).use { p.store(it, "test") }
        val original = source.readBytes()
        val firstSnapshot = KeywordReplyConfigMigration.prepare(legacy, destination).getOrThrow()!!
        verify(source.readBytes().contentEquals(original), "original byte identical")
        verify(firstSnapshot.rules == 2 && firstSnapshot.issues == 2, "snapshot counts")
        verify(File(destination, "config-${firstSnapshot.sourceSha256}.prop").readBytes().contentEquals(original), "backup exact")
        val saved = firstSnapshot.file.readBytes()
        val secondSnapshot = KeywordReplyConfigMigration.prepare(legacy, destination).getOrThrow()!!
        verify(secondSnapshot.file == firstSnapshot.file && secondSnapshot.file.readBytes().contentEquals(saved), "retry idempotent")
        source.appendText("\nnew_setting=中文\n", Charsets.UTF_8)
        val changed = KeywordReplyConfigMigration.prepare(legacy, destination).getOrThrow()!!
        verify(changed.file != firstSnapshot.file && firstSnapshot.file.isFile, "new source retains old snapshots")
        source.writeText("kr_rules=bad-json\n")
        verify(KeywordReplyConfigMigration.prepare(legacy, destination).isFailure, "malformed config fails")
        verify(destination.listFiles()!!.count { it.extension == "json" } == 2, "failure adds no completion marker")
        verify(destination.listFiles()!!.none { it.name.endsWith(".tmp") }, "temporary files cleaned")
        verify(source.readText() == "kr_rules=bad-json\n", "failure original preserved")
        source.writeBytes(original)
        val backup = File(destination, "config-${firstSnapshot.sourceSha256}.prop")
        backup.writeText("corrupted")
        verify(KeywordReplyConfigMigration.prepare(legacy, destination).isFailure, "idempotent retry verifies original backup")
        verify(firstSnapshot.file.readBytes().contentEquals(saved), "corrupt backup does not overwrite snapshot")
        backup.writeBytes(original)
        verify(KeywordReplyConfigMigration.prepare(legacy, destination).getOrThrow()!!.file == firstSnapshot.file, "backup restored permits retry")
        val sharedLock = File(root, "shared-source.lock")
        java.nio.channels.FileChannel.open(sharedLock.toPath(), java.nio.file.StandardOpenOption.CREATE,
            java.nio.file.StandardOpenOption.WRITE).use { channel ->
            channel.lock().use {
                verify(KeywordReplyConfigMigration.prepare(legacy, destination, sharedLock).isFailure, "busy same-process source lock fails for retry")
            }
        }
        verify(KeywordReplyConfigMigration.prepare(legacy, destination, sharedLock).getOrThrow()!!.file == firstSnapshot.file, "shared source lock retry succeeds")
        java.io.RandomAccessFile(source, "rw").use { it.setLength(8L * 1024 * 1024 + 1) }
        verify(KeywordReplyConfigMigration.prepare(legacy, destination).isFailure, "oversized input rejected before allocation")
        verify(destination.listFiles()!!.none { it.name.endsWith(".tmp") }, "oversized failure leaves no temporary file")
    } finally { root.deleteRecursively() }
    checks += runMatchTransferCloudRegression()
    checks += runAiImportRegression()
    checks += runRuleEngineRegression()
    checks += runIngressRegression()
    checks += runExecutorRegression()
    checks += runRuntimeRegression()
    checks += runMusicPolicyRegression()
    checks += runMediaRegression()
    checks += runBotPolicyRegression()
    checks += runActivationRegression()
    checks += runBotDispatcherRegression()
    checks += runConfigStoreRegression()
    checks += runSettingsModelRegression()
    checks += runVoiceSelectionRegression()
    checks += runBotReplyRegression()
    CapabilityRegression.run()
    checks += CapabilityRegression.passed()
    println("Native keyword migration/policy/engine: $checks assertions passed")
}
