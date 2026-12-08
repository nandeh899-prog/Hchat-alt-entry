package com.aeonlab.toolkit.hooks.items.keywordreply

import android.content.Context
import com.aeonlab.toolkit.event.Events
import com.aeonlab.toolkit.hooks.core.BaseFeature
import com.aeonlab.toolkit.hooks.core.FeatureContext
import com.aeonlab.toolkit.hooks.core.DexInstallScheduler
import com.aeonlab.toolkit.preferences.AeonLabStorage
import com.aeonlab.toolkit.ui.FeatureSettingsProvider
import com.aeonlab.toolkit.ui.SimpleFeatureSettingsProvider
import com.aeonlab.toolkit.utils.HLog
import java.io.File

class KeywordReplyFeature : BaseFeature() {
    override fun featureId() = ID
    override fun name() = "关键词回复"
    override fun onFeatureInit(context: FeatureContext) {
        registerSettingsProvider(object : SimpleFeatureSettingsProvider(ID, name(),
            "关键词规则、多类型回复、AI 与点歌", FeatureSettingsProvider.CATEGORY_PRACTICAL) {})
    }
    override fun onFeatureInstall(context: FeatureContext) {
        KeywordReplyRuntime.attach(context)
        HLog.i("[AeonLab:KeywordReply] 功能已挂载 enabled=${KeywordReplyRuntime.enabled(context.hostContext())}")
        subscribe(Events.DexReady::class.java) {
            HLog.i("[AeonLab:KeywordReply] 公共API预热完成")
            if (KeywordReplyRuntime.enabled(context.hostContext())) {
                DexInstallScheduler.schedule("$ID:engine", name(), stage = DexInstallScheduler.Stage.WARMUP) {
                    KeywordReplyRuntime.reload().isSuccess
                }
            }
        }
    }
    override fun onFeatureDestroy(context: FeatureContext) { KeywordReplyRuntime.detach(context) }
    companion object { const val ID = "keyword_reply" }
}

object KeywordReplyRuntime {
    const val PREFS = "aeonlab_keyword_reply"
    const val ENABLE = "enabled"
    const val ENGINE_ID = "builtin:keyword_reply"
    @Volatile private var owner: FeatureContext? = null
    @Synchronized fun attach(context: FeatureContext) { owner = context }
    fun enabled(context: Context) = AeonLabStorage.preferences(context, PREFS).getBoolean(ENABLE, false)
    @Synchronized fun detach(context: FeatureContext) {
        if (owner !== context) return
        runtime?.close()
        runtime = null
        owner = null
    }
    /** 旧插件目录只用于一次性迁移读取，不再作为运行引擎。 */
    private fun legacyDirectory(context: FeatureContext): File =
        File(context.hostContext().filesDir, "AeonLab/keyword_reply")

    @Volatile private var runtime: KeywordReplyNativeRuntime? = null

    /** 生产入口：只装载原生运行端，不再复制或启动 BeanShell 引擎。 */
    @Synchronized fun reload(): Result<Unit> = runCatching {
        val context = owner ?: error("功能尚未就绪，请进入微信内模块设置")
        runtime?.close()
        runtime = null
        if (!enabled(context.hostContext())) return@runCatching
        val document = KeywordReplyNativeSettings.load(context.hostContext()).getOrThrow()
        val snapshot = document.snapshot
        val issues = KeywordReplyActivation.issues(snapshot)
        check(issues.isEmpty()) { issues.joinToString("；") }
        val instance = KeywordReplyRuntimeFactory.create(context.hostContext(), snapshot) {
            owner != null && enabled(context.hostContext())
        }
        check(instance.install()) { "消息接口尚未就绪，请稍后重试" }
        runtime = instance
    }.onFailure { HLog.e("[AeonLab:KeywordReply] 原生运行端启动失败", it) }

    /** 设置入口统一走模块设置页，关键词回复页已切换为原生实现。 */
    fun openSettings(context: Context): Result<Unit> = runCatching {
        com.aeonlab.toolkit.ui.SettingsUI.show(context)
    }.onFailure { HLog.e("[AeonLab:KeywordReply] 打开原生设置失败", it) }

    data class MigrationPreview(val rules: Int, val issues: Int, val aiProfiles: Int)

    /** IO 线程调用；只生成私有候选与精确备份，发送入口保持原有状态。 */
    fun prepareMigration(): Result<MigrationPreview?> = runCatching {
        val context = owner ?: error("功能尚未就绪，请进入微信内模块设置")
        val legacy = legacyDirectory(context)
        val storage = AeonLabStorage.storageDir(context.hostContext())
        // 与 ScriptPluginBridge.withConfigFileLock 使用完全相同的路径与命名算法。
        val sourceLock = File(File(storage, "script_plugin_locks"),
            "${Integer.toHexString(legacy.absolutePath.hashCode())}.lock")
        val snapshot = KeywordReplyConfigMigration.prepare(legacy, File(storage, "keyword_reply_native"), sourceLock)
            .getOrThrow() ?: return@runCatching null
        val json = org.json.JSONObject(snapshot.file.readText(Charsets.UTF_8))
        MigrationPreview(snapshot.rules, snapshot.issues, json.getJSONObject("aiProfiles").length())
    }.onFailure { HLog.e("[AeonLab:KeywordReply] 原生迁移预检失败", it) }
}
