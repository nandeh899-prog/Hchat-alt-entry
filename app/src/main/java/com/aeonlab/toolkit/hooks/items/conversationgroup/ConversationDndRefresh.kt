package com.aeonlab.toolkit.hooks.items.conversationgroup
import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import com.aeonlab.toolkit.hooks.api.contact.WeChatContactChangeApi
import com.aeonlab.toolkit.hooks.api.core.WeChatApis
import com.aeonlab.toolkit.utils.HLog
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean

/** Confirm readable native state before rebinding; SDK acceptance is not completion. */
internal object ConversationDndRefresh {
    private const val TIMEOUT_MS = 90_000L
    private val lock = Any()
    private val watches = mutableSetOf<Watch>()
    fun watch(activity: Activity, baseline: Map<String, Boolean?>, enabled: Boolean,
              canceled: AtomicBoolean, batchId: String, startedAt: Long): Watch? = synchronized(lock) {
        if (baseline.isEmpty() || canceled.get() || activity.isFinishing || activity.isDestroyed)
            return@synchronized null
        val api = WeChatApis.contactChanges()
        if (api == null || !api.isAvailable) return@synchronized null
        val watch = Watch(activity, baseline, enabled, canceled, batchId, startedAt)
        watches.add(watch)
        try {
            watch.start(api)
            watch
        } catch (error: Throwable) {
            watch.close()
            HLog.e("[AeonLab:ConversationGroup] 注册免打扰状态监听失败", error)
            null
        }
    }
    fun cancelAll() = synchronized(lock) { watches.toList().forEach { it.close() } }
    class Watch(
        activity: Activity,
        private val baseline: Map<String, Boolean?>,
        private val enabled: Boolean,
        private val canceled: AtomicBoolean,
        private val batchId: String,
        private val startedAt: Long
    ) : Application.ActivityLifecycleCallbacks {
        private val owner = WeakReference(activity)
        private val application = activity.application
        private val main = Handler(Looper.getMainLooper())
        private val thread = HandlerThread("AeonDndState").apply { start() }
        private val worker = Handler(thread.looper)
        private var subscription: WeChatContactChangeApi.Subscription? = null
        private var registered = false
        private var closed = false
        private var completed = false
        private var refreshPending = false
        private var notifications = 0
        private val accepted = mutableSetOf<String>()
        private val confirmed = mutableSetOf<String>()
        private var expiresAt = SystemClock.uptimeMillis() + TIMEOUT_MS
        private fun timing(message: String) = ConversationGlobalMenu.trace(
            "[AeonLab:ConversationGroup] DND batch=$batchId t=${SystemClock.uptimeMillis() - startedAt}ms $message",
            application
        )
        private fun alive(): Activity? {
            if (closed) return null
            val activity = owner.get()
            if (canceled.get() || activity == null || activity.isFinishing || activity.isDestroyed ||
                SystemClock.uptimeMillis() >= expiresAt) {
                close()
                return null
            }
            return activity
        }
        private fun queueRefresh() {
            if (!refreshPending) {
                refreshPending = true
                main.postDelayed(refresh, 100L)
            }
        }
        private val refresh = Runnable {
            val activity = synchronized(lock) {
                refreshPending = false
                alive()
            }
            if (activity != null) {
                synchronized(lock) { timing("refresh-start confirmed=${confirmed.size}/${accepted.size}") }
                runCatching {
                    ConversationGlobalMenu.refreshAfterContactChange(activity, false, "DND batch=$batchId")
                    synchronized(lock) { timing("native-refresh-return confirmed=${confirmed.size}/${accepted.size}") }
                }.onFailure { HLog.e("[AeonLab:ConversationGroup] 免打扰状态确认后刷新失败", it) }
                synchronized(lock) {
                    if (completed && confirmed.containsAll(accepted)) close()
                }
            }
        }
        private val check = object : Runnable {
            override fun run() {
                val pending = synchronized(lock) {
                    if (alive() == null) return
                    (accepted - confirmed).toList()
                }
                val api = WeChatApis.conversations()
                var unreadable = 0
                for ((pendingIndex, talker) in pending.withIndex()) {
                    if (synchronized(lock) { alive() == null }) return
                    // Never hold the watch lock while calling into WeChat/database code.
                    val readStartedAt = SystemClock.uptimeMillis()
                    val state = runCatching { api?.getWechatDoNotDisturbState(talker) }
                        .onFailure {
                            if (!reportedReadFailure) {
                                reportedReadFailure = true
                                HLog.e("[AeonLab:ConversationGroup] 读取免打扰状态失败", it)
                            }
                        }.getOrNull()
                    val readMs = SystemClock.uptimeMillis() - readStartedAt
                    val kind = if (talker.endsWith("@chatroom") || talker.endsWith("@im.chatroom")) "chatroom" else "contact"
                    timing("state-read phase=poll item=${pendingIndex + 1}/${pending.size} kind=$kind duration=${readMs}ms result=$state")
                    synchronized(lock) {
                        if (alive() == null) return
                        if (state == null) unreadable++
                        else if (state == enabled && confirmed.add(talker)) {
                            timing("state-confirmed count=${confirmed.size}/${accepted.size} changed=${baseline[talker]?.let { it != state }}")
                            // Let confirmed rows refresh while later database reads are still running.
                            queueRefresh()
                        }
                    }
                }
                synchronized(lock) {
                    if (alive() == null) return
                    if (completed && confirmed.containsAll(accepted)) queueRefresh()
                    if (completed && unreadable > 0 && !reportedUnreadable) {
                        reportedUnreadable = true
                        timing("state-unreadable count=$unreadable; bounded-wait")
                    }
                    worker.removeCallbacks(this)
                    worker.postDelayed(this, 250L)
                }
            }
        }
        private var reportedReadFailure = false
        private var reportedUnreadable = false
        fun start(api: WeChatContactChangeApi) {
            application.registerActivityLifecycleCallbacks(this)
            registered = true
            timing("baseline total=${baseline.size} unknown=${baseline.values.count { it == null }} already=${baseline.values.count { it == enabled }}")
            subscription = api.subscribe { change ->
                val db = change.databaseChange
                if (db != null && db.table.equals("rcontact", ignoreCase = true) &&
                    (change.wxId() in baseline || db.whereArgs?.any { it in baseline } == true)) {
                    worker.post {
                        synchronized(lock) {
                            if (alive() != null) {
                                notifications++
                                timing("contact count=$notifications")
                                worker.removeCallbacks(check)
                                worker.post(check)
                            }
                        }
                    }
                }
            }
            worker.post(check)
        }
        fun keepAlive() = synchronized(lock) {
            if (!closed) expiresAt = SystemClock.uptimeMillis() + TIMEOUT_MS
        }
        fun submitted(talker: String, success: Boolean) = synchronized(lock) {
            if (!closed && success) accepted.add(talker)
        }
        fun finish(success: Boolean) = synchronized(lock) {
            if (!success || canceled.get()) { close(); return@synchronized }
            if (alive() == null) return@synchronized
            completed = true
            timing("submission-complete accepted=${accepted.size} confirmed=${confirmed.size}")
            worker.removeCallbacks(check)
            worker.post(check)
        }
        fun close() = synchronized(lock) {
            if (closed) return@synchronized
            closed = true
            timing("close canceled=${canceled.get()} confirmed=${confirmed.size}/${accepted.size} notifications=$notifications")
            main.removeCallbacksAndMessages(null)
            worker.removeCallbacksAndMessages(null)
            thread.quitSafely()
            subscription?.unsubscribe()
            subscription = null
            if (registered) runCatching { application.unregisterActivityLifecycleCallbacks(this) }
            registered = false
            owner.clear()
            watches.remove(this)
        }
        override fun onActivityDestroyed(activity: Activity) {
            synchronized(lock) { if (owner.get() === activity) close() }
        }
        override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
    }
}
