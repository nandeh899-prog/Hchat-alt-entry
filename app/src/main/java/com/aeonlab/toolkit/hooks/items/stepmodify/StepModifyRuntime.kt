package com.aeonlab.toolkit.hooks.items.stepmodify

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import com.aeonlab.toolkit.hooks.api.core.WeChatApis
import com.aeonlab.toolkit.hooks.core.FeatureContext
import com.aeonlab.toolkit.utils.HLog

/** 修改步数：按设置的步数上报微信运动，可每天自动上传一次。 */
internal class StepModifyRuntime(
    private val context: FeatureContext,
    private val logger: (String, Throwable?) -> Unit
) {
    private val host = context.hostContext()
    private val main = Handler(Looper.getMainLooper())

    @Volatile private var attemptIndex = 0
    @Volatile private var lastAttemptAt = 0L
    @Volatile private var stopped = false
    private var foregroundCallbacks: Application.ActivityLifecycleCallbacks? = null

    private val uploadTask = Runnable { attemptUpload() }
    private val dailyTask = Runnable {
        if (stopped) return@Runnable
        attemptIndex = 0
        scheduleAttempt(1_500L)
        scheduleNextDay()
    }

    fun start() {
        stopped = false
        if (!StepModifySettings.autoDaily(host)) return
        installForegroundObserver()
        if (!StepModifySettings.uploadedToday(host)) {
            scheduleAttempt(FIRST_DELAY_MS)
        }
        scheduleNextDay()
    }

    fun destroy() {
        stopped = true
        main.removeCallbacksAndMessages(null)
        foregroundCallbacks?.let { callbacks ->
            runCatching {
                (host.applicationContext as? Application)?.unregisterActivityLifecycleCallbacks(callbacks)
            }
        }
        foregroundCallbacks = null
    }

    private fun installForegroundObserver() {
        if (foregroundCallbacks != null) return
        val app = host.applicationContext as? Application ?: return
        val callbacks = object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) {
                if (stopped) return
                if (!StepModifySettings.autoDaily(host)) return
                if (StepModifySettings.uploadedToday(host)) return
                val now = System.currentTimeMillis()
                if (now - lastAttemptAt < FOREGROUND_RETRY_GAP_MS) return
                attemptIndex = 0
                scheduleAttempt(FOREGROUND_DELAY_MS)
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityStarted(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        }
        runCatching {
            app.registerActivityLifecycleCallbacks(callbacks)
            foregroundCallbacks = callbacks
        }.onFailure { logger("修改步数: 前台监听安装失败", it) }
    }

    private fun scheduleAttempt(delayMs: Long) {
        if (stopped) return
        main.removeCallbacks(uploadTask)
        main.postDelayed(uploadTask, delayMs)
    }

    private fun attemptUpload() {
        if (stopped) return
        if (!StepModifySettings.autoDaily(host)) return
        if (StepModifySettings.uploadedToday(host)) return
        lastAttemptAt = System.currentTimeMillis()
        val steps = StepModifySettings.resolveSteps(host)
        val api = runCatching { WeChatApis.messages() }.getOrElse {
            logger("修改步数: 获取消息 API 异常", it)
            null
        }
        if (api == null) {
            retryOrWait("消息API未就绪", steps)
            return
        }
        val ok = runCatching { api.uploadDeviceStep(steps.toLong()) }.getOrElse {
            logger("修改步数: 上传异常", it)
            false
        }
        if (ok) {
            StepModifySettings.markUploaded(host)
            attemptIndex = 0
        } else {
            retryOrWait("上传失败", steps)
        }
    }

    private fun retryOrWait(reason: String, steps: Int) {
        attemptIndex++
        val delay = RETRY_DELAYS_MS.getOrElse(attemptIndex - 1) { RETRY_DELAYS_MS.last() }
        if (attemptIndex > RETRY_DELAYS_MS.size) {
            HLog.e(TAG + " 步数上传多次失败，等待前台或跨天再试: reason=" + reason + " steps=" + steps, null)
            return
        }
        scheduleAttempt(delay)
    }

    private fun scheduleNextDay() {
        if (stopped) return
        main.removeCallbacks(dailyTask)
        val now = System.currentTimeMillis()
        val calendar = java.util.Calendar.getInstance().apply {
            timeInMillis = now
            add(java.util.Calendar.DAY_OF_YEAR, 1)
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 5)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        val delay = (calendar.timeInMillis - now).coerceAtLeast(60_000L)
        main.postDelayed(dailyTask, delay)
    }

    companion object {
        const val TAG = "[Hchat:StepModify]"
        private const val FIRST_DELAY_MS = 4_000L
        private const val FOREGROUND_DELAY_MS = 2_500L
        private const val FOREGROUND_RETRY_GAP_MS = 60_000L
        private val RETRY_DELAYS_MS = longArrayOf(
            10_000L,
            30_000L,
            60_000L,
            120_000L,
            300_000L,
            600_000L,
            1_800_000L
        )
    }
}
