package com.aeonlab.toolkit.hooks.items.voicecountdown

import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.aeonlab.toolkit.dexkit.locators.VoiceCountdownLocators
import com.aeonlab.toolkit.hooks.api.core.WeChatApis
import com.aeonlab.toolkit.hooks.core.FeatureContext
import com.aeonlab.toolkit.xposed.compat.XC_MethodHook
import com.aeonlab.toolkit.xposed.compat.XC_MethodHook.MethodHookParam
import com.aeonlab.toolkit.hooks.core.HookRegistry
import com.aeonlab.toolkit.utils.HLog
import java.io.File
import java.lang.ref.WeakReference
import java.lang.reflect.Member
import java.lang.reflect.Modifier
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap

/**
 * 语音播放倒计时运行时。
 *
 * 微信聊天语音并不走系统 MediaPlayer，而是 MicroMsg.SceneVoicePlayer。这里通过 DexKit 定位
 * 其播放/停止/暂停入口（定位逻辑在 dexkit/locators，运行时不直接调用 DexKit），播放时直接
 * 把剩余秒数追加到会话标题（昵称）后面，停止/暂停/结束时恢复原标题。
 */
class VoiceCountdownRuntime(private val context: FeatureContext) {
    @Volatile private var destroyed = false
    @Volatile private var installed = false
    @Volatile private var activeSource: String? = null

    private val main = Handler(Looper.getMainLooper())
    private val hooked = Collections.newSetFromMap(ConcurrentHashMap<Member, Boolean>())
    private var titleView: WeakReference<TextView>? = null
    private var titleOriginalText: String? = null
    private var titleAppliedText: String? = null
    private var ticker: Runnable? = null

    init {
        synchronized(liveRuntimes) { liveRuntimes[this] = true }
    }

    @Synchronized
    fun install(): Boolean {
        if (destroyed || installed) return true
        if (!VoiceCountdownSettings.enabled(context.hostContext())) {
            return true
        }
        val members = runCatching { VoiceCountdownLocators.findVoicePlayerMembers(context) }
            .getOrElse {
                HLog.e(TAG + " 定位语音播放器异常: " + (it.message ?: ""), it)
                null
            }
        if (members == null) {
            HLog.e(TAG + " 定位语音播放器失败（MicroMsg.SceneVoicePlayer 播放入口未找到）")
            return false
        }
        val start = hook(members.start) { param -> onPlayStart(param) }
        val stop = members.stop?.let { hook(it) { onPlayStop("stop") } } ?: false
        val pause = members.pause?.let { method ->
            hook(method) { param ->
                val result = param.result as? Boolean
                if (result != false) onPlayStop("pause")
            }
        } ?: false
        val resume = members.resume?.let { method ->
            hook(method) { param ->
                val result = param.result as? Boolean
                if (result != false) onPlayResume()
            }
        } ?: false
        installed = start
        return installed
    }

    fun destroy() {
        destroyed = true
        installed = false
        synchronized(liveRuntimes) { liveRuntimes.remove(this) }
        restoreTitle()
    }

    private fun hook(member: Member, onAfter: (MethodHookParam) -> Unit): Boolean {
        if (member is java.lang.reflect.Method &&
            (Modifier.isAbstract(member.modifiers) || member.declaringClass.isInterface)
        ) return false
        if (!hooked.add(member)) return true
        return runCatching {
            HookRegistry.get().hook(member, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    runCatching { onAfter(param) }.onFailure {
                        HLog.e(TAG + " 回调异常: " + (it.message ?: ""), it)
                    }
                }
            })
            true
        }.getOrElse {
            hooked.remove(member)
            HLog.e(TAG + " Hook 安装失败: " + member + " " + (it.message ?: ""), it)
            false
        }
    }

    private fun onPlayStart(param: MethodHookParam) {
        if (!VoiceCountdownSettings.enabled(context.hostContext())) return
        val result = param.result as? Boolean
        if (result == false) return
        val args = param.args ?: return
        val raw = args.getOrNull(0) as? String ?: return
        if (raw.isBlank()) return
        activeSource = raw
        // 时长解析可能要读 DB / 解码文件头，放到后台线程，避免卡聊天页。
        val token = raw
        Thread({
            val duration = resolveDuration(raw)
            main.post {
                if (destroyed || activeSource != token) return@post
                if (duration <= 0) {
                    return@post
                }
                bindTitle(duration)
                startTicker(duration)
            }
        }, "Hchat-VoiceCountdown").apply { isDaemon = true }.start()
    }

    private fun onPlayStop(reason: String) {
        if (activeSource == null) return
        activeSource = null
        restoreTitle()
    }

    private fun onPlayResume() {
        val source = activeSource ?: return
        Thread({
            val duration = resolveDuration(source)
            main.post {
                if (destroyed || activeSource != source || duration <= 0) return@post
                bindTitle(duration)
                startTicker(duration)
            }
        }, "Hchat-VoiceCountdown").apply { isDaemon = true }.start()
    }

    private fun resolveDuration(fileName: String): Int {
        val baseName = runCatching { File(fileName).name }.getOrNull().orEmpty()
        val candidates = buildList {
            add(fileName)
            if (baseName.isNotBlank() && baseName != fileName) add(baseName)
            if (baseName.startsWith("msg_amr_")) add(baseName.removePrefix("msg_amr_"))
            if (baseName.startsWith("msg_")) add(baseName.removePrefix("msg_"))
            baseName.substringBeforeLast('.').takeIf { it.isNotBlank() }?.let(::add)
        }
        val fromStore = candidates.firstNotNullOfOrNull { name ->
            runCatching { WeChatApis.media()?.voices()?.storedDurationMillis(name) }
                .getOrNull()
                ?.takeIf { it in MIN_DURATION_MS..VoiceCountdownModel.MAX_VOICE_DURATION_MS }
        }
        if (fromStore != null) {
            return fromStore
        }
        val file = File(fileName)
        if (!file.isFile) return 0
        // 1) 直接解析 AMR 帧头，不依赖系统解码器。
        val amr = runCatching {
            val limit = minOf(file.length(), 2L * 1024L * 1024L).toInt()
            file.inputStream().use { input ->
                val buffer = ByteArray(limit)
                var read = 0
                while (read < limit) {
                    val count = input.read(buffer, read, limit - read)
                    if (count <= 0) break
                    read += count
                }
                VoiceCountdownModel.amrDurationMillis(buffer.copyOf(read))
            }
        }.getOrNull()
        if (amr != null) {
            return amr
        }
        // 2) 再试系统解码器（mp3 等非 AMR 语音）。
        val mediaDuration = runCatching {
            val player = android.media.MediaPlayer()
            try {
                player.setDataSource(file.absolutePath)
                player.prepare()
                player.duration
            } finally {
                runCatching { player.release() }
            }
        }.onFailure {
        }.getOrNull()
        if (mediaDuration != null && mediaDuration in MIN_DURATION_MS..VoiceCountdownModel.MAX_VOICE_DURATION_MS) {
            return mediaDuration
        }
        val estimated = VoiceCountdownModel.estimatedAmrDurationMillis(file.length())
        if (estimated != null) {
            return estimated
        }
        return 0
    }

    private fun startTicker(durationMs: Int) {
        stopTicker()
        val startedAt = SystemClock.elapsedRealtime()
        val runnable = object : Runnable {
            override fun run() {
                if (destroyed || activeSource == null) return
                val elapsed = SystemClock.elapsedRealtime() - startedAt
                val remaining = VoiceCountdownModel.remainingMillis(elapsed, durationMs)
                updateTitle(remaining)
                if (remaining <= 0L) {
                    onPlayStop("finished")
                    return
                }
                main.postDelayed(this, TICK_MS)
            }
        }
        ticker = runnable
        main.postDelayed(runnable, TICK_MS)
    }

    private fun stopTicker() {
        ticker?.let { main.removeCallbacks(it) }
        ticker = null
    }

    /** 找到当前聊天标题（昵称），把剩余秒数追加在后面。 */
    private fun bindTitle(durationMs: Int) {
        main.post {
            val activity = findCurrentActivity()
            if (activity == null || activity.isFinishing || activity.isDestroyed) {
                return@post
            }
            val target = findChatTitleView(activity)
            if (target == null) {
                return@post
            }
            titleOriginalText = target.text?.toString()
            titleView = WeakReference(target)
            titleAppliedText = titleText(titleOriginalText, durationMs.toLong())
            target.text = titleAppliedText
        }
    }

    private fun updateTitle(remainingMs: Long) {
        val view = titleView?.get()
        if (view == null || !view.isAttachedToWindow) {
            titleView = null
            // 标题查找只在每次播放开始时做一次，失败后不要每秒重试刷日志。
            return
        }
        val text = titleText(titleOriginalText, remainingMs)
        if (view.text?.toString() != text) view.text = text
        titleAppliedText = text
    }

    private fun titleText(original: String?, remainingMs: Long): String =
        original.orEmpty().trimEnd() + " " + VoiceCountdownModel.formatBubbleRemaining(remainingMs)

    /** 停止/暂停时恢复标题原始文本，避免残留倒计时。 */
    private fun restoreTitle() {
        main.post {
            val view = titleView?.get()
            val original = titleOriginalText
            val applied = titleAppliedText
            titleView = null
            titleOriginalText = null
            titleAppliedText = null
            if (view == null || original == null) return@post
            if (view.isAttachedToWindow && (applied == null || view.text?.toString() == applied)) {
                view.text = original
            }
        }
    }

    /** 在当前页面顶部找与当前聊天显示名匹配的标题 TextView。 */
    private fun findChatTitleView(activity: Activity): TextView? {
        val root = activity.window?.decorView as? ViewGroup ?: return null
        val talker = runCatching { WeChatApis.chatPage()?.currentTalker() }.getOrNull().orEmpty()
        val expected = runCatching { WeChatApis.users()?.displayName(talker) }.getOrNull().orEmpty()
        val decorLocation = IntArray(2)
        root.getLocationOnScreen(decorLocation)
        val maxTitleBottom = decorLocation[1] + (root.height * 0.25f).toInt()
        val candidates = ArrayList<TextView>()
        collectTitleCandidates(root, decorLocation[1], maxTitleBottom, candidates, 0)
        if (expected.isBlank()) return null
        val matched = candidates.filter { text ->
            VoiceCountdownModel.titleMatches(text.text?.toString(), expected)
        }
        if (matched.isNotEmpty()) {
            return matched.first()
        }
        return null
    }

    private fun collectTitleCandidates(
        view: View,
        decorTop: Int,
        maxTitleBottom: Int,
        result: MutableList<TextView>,
        depth: Int
    ) {
        if (depth > 40) return
        if (view is TextView && view.isShown) {
            val text = view.text?.toString().orEmpty()
            if (text.isNotBlank()) {
                val location = IntArray(2)
                view.getLocationOnScreen(location)
                val bottom = location[1] + view.height
                if (location[1] >= decorTop && bottom <= maxTitleBottom) result.add(view)
            }
        }
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                collectTitleCandidates(view.getChildAt(index), decorTop, maxTitleBottom, result, depth + 1)
            }
        }
    }

    private fun findCurrentActivity(): Activity? {
        runCatching { WeChatApis.currentActivity()?.currentActivity() as? Activity }
            .getOrNull()
            ?.takeIf { !it.isFinishing && !it.isDestroyed }
            ?.let { return it }
        return null
    }
    @Synchronized
    private fun onSettingsChanged() {
        if (destroyed) return
        if (!VoiceCountdownSettings.enabled(context.hostContext())) {
            activeSource = null
            restoreTitle()
            return
        }
        if (!installed) {
            com.aeonlab.toolkit.hooks.core.DexInstallScheduler.schedule(VoiceCountdownFeature.ID + ".enable", "语音播放倒计时") { install() }
        }
    }

    companion object {
        private val DURATION_TEXT = Regex("^\\s*\\d{1,3}\\s*[\u2033\"]\\s*$")
        private const val TAG = "[Hchat:VoiceCountdown]"
        private const val TICK_MS = 200L
        private const val MIN_DURATION_MS = 500
        private val liveRuntimes =
            Collections.synchronizedMap(WeakHashMap<VoiceCountdownRuntime, Boolean>())

        fun notifySettingsChanged() {
            val snapshot = synchronized(liveRuntimes) { liveRuntimes.keys.toList() }
            Handler(Looper.getMainLooper()).post {
                snapshot.forEach { runtime ->
                    runCatching { runtime.onSettingsChanged() }.onFailure {
                        HLog.e(TAG + " 设置变更处理异常: " + (it.message ?: ""), it)
                    }
                }
            }
        }
    }
}
