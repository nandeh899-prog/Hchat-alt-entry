package com.aeonlab.toolkit.hooks.items.keywordreply

import android.content.Context
import com.aeonlab.toolkit.xposed.compat.CompatRuntime
import com.aeonlab.toolkit.BuildConfig
import com.aeonlab.toolkit.event.Events
import com.aeonlab.toolkit.hooks.core.BaseFeature
import com.aeonlab.toolkit.hooks.core.FeatureContext
import com.aeonlab.toolkit.hooks.core.DexInstallScheduler
import com.aeonlab.toolkit.hooks.items.script.ScriptMessageHook
import com.aeonlab.toolkit.hooks.items.script.ScriptPluginRuntime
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
        subscribe(Events.DexReady::class.java) {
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
        ScriptPluginRuntime.setBuiltinEngine(context.hostContext(), descriptor(context), false)
        owner = null
    }
    private fun descriptor(context: FeatureContext): ScriptPluginRuntime.ScriptPlugin {
        val dir = File(context.hostContext().filesDir, "AeonLab/keyword_reply")
        return ScriptPluginRuntime.ScriptPlugin(ENGINE_ID, "关键词回复", dir, File(dir, "main.java"),
            "难得糊涂 คิดถึง", "1.2.30", "2026-09-21")
    }
    @Synchronized fun reload(): Result<Unit> = runCatching {
        val context = owner ?: error("功能尚未就绪，请进入微信内模块设置")
        val plugin = descriptor(context)
        if (!enabled(context.hostContext())) {
            ScriptPluginRuntime.setBuiltinEngine(context.hostContext(), plugin, false).getOrThrow()
            return@runCatching
        }
        check(ScriptMessageHook.install(context)) { "消息接口尚未就绪，请稍后重试" }
        check(plugin.dir.isDirectory || plugin.dir.mkdirs()) { "无法创建内置引擎目录" }
        for (name in listOf("main.java", "ai_engine.java", "diange_engine.java")) {
            val bytes = readAsset(context, name)
            val target = File(plugin.dir, name)
            if (!target.isFile || !target.readBytes().contentEquals(bytes)) {
                val temp = File(plugin.dir, "$name.tmp")
                temp.writeBytes(bytes)
                check(temp.renameTo(target)) { "更新内置引擎失败: $name" }
            }
        }
        ScriptPluginRuntime.setBuiltinEngine(context.hostContext(), plugin, true).getOrThrow()
    }.onFailure { HLog.e("[AeonLab:KeywordReply] 内置引擎切换失败", it) }
    fun openSettings(): Result<Unit> = ScriptPluginRuntime.callOpenSettings(ENGINE_ID)
        .recoverCatching { error ->
            throw IllegalStateException(
                if (error.message?.contains("未开启") == true) {
                    "内置引擎尚未加载，请先启用关键词回复并等待加载完成"
                } else {
                    error.message ?: "打开设置失败"
                },
                error
            )
        }

    /**
     * 模块资源优先从模块 Context 读取；createPackageContext 失败时上下文会回退成微信 Context，
     * 那里没有内置引擎资源，因此再按模块 APK 直接读取，避免把资源缺失误报成插件未开启。
     */
    private fun readAsset(context: FeatureContext, name: String): ByteArray {
        val path = "keyword_reply/$name"
        runCatching { context.moduleContext().assets.open(path).use { it.readBytes() } }
            .onSuccess { return it }
            .onFailure { HLog.e("[AeonLab:KeywordReply] 模块 Context 资源读取失败: $path ${it.message}", it) }
        for (apk in moduleApkCandidates(context)) {
            val bytes = runCatching {
                java.util.zip.ZipFile(apk).use { zip ->
                    val entry = zip.getEntry("assets/$path") ?: return@use null
                    zip.getInputStream(entry).use { it.readBytes() }
                }
            }.onFailure { HLog.e("[AeonLab:KeywordReply] APK 资源读取失败: ${apk.absolutePath}", it) }.getOrNull()
            if (bytes != null) {
                HLog.e("[AeonLab:KeywordReply] 已从模块 APK 读取内置资源: $path ${apk.absolutePath}")
                return bytes
            }
        }
        error("无法读取内置引擎资源: $path")
    }

    /**
     * 模块 Context 创建失败时会回退成微信 Context，读不到模块 assets；
     * 优先使用现代框架提供的模块 ApplicationInfo，避免宿主包可见性限制；再尝试包管理器等候选。
     */
    private fun moduleApkCandidates(context: FeatureContext): List<File> {
        val candidates = ArrayList<File>(4)
        CompatRuntime.moduleApkPath()?.let { candidates.add(File(it)) }
        runCatching {
            context.hostContext().packageManager
                .getApplicationInfo(BuildConfig.APPLICATION_ID, 0).sourceDir
        }.getOrNull()?.let { candidates.add(File(it)) }
        runCatching { context.moduleContext().applicationInfo.sourceDir }
            .getOrNull()?.let { candidates.add(File(it)) }
        runCatching {
            File(KeywordReplyFeature::class.java.protectionDomain.codeSource.location.toURI())
        }.getOrNull()?.let { candidates.add(it) }
        val usable = candidates.filter { it.isFile }.distinct()
        if (usable.isEmpty()) {
            HLog.e("[AeonLab:KeywordReply] 未找到模块 APK，候选: " + candidates.joinToString { it.absolutePath })
        }
        return usable
    }
}
