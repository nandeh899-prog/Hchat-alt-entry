package com.aeonlab.toolkit.hooks.api.conversation

import android.os.Looper
import android.os.SystemClock
import com.aeonlab.toolkit.hooks.api.core.WeChatApis
import com.aeonlab.toolkit.utils.HLog
import java.util.concurrent.atomic.AtomicBoolean

/** 取消停止后续操作，不能撤销已经提交的原生清理。 */
object ConversationCleanup {
    fun run(ids: List<String>, deleteConversation: Boolean, canceled: AtomicBoolean): Int {
        check(Looper.myLooper() != Looper.getMainLooper())
        val targets = ids.map { it.trim() }.distinct()
        val conversations = WeChatApis.conversations() ?: return 0
        val store = WeChatApis.messageStore() ?: return 0
        val existing = conversations.getRecentConversationUsernames(10000).toHashSet()
        if (targets.isEmpty() || targets.any { it.isBlank() || it !in existing }) return 0
        if (targets.any { store.hasConversationMessagesOrNull(it) == null }) return 0
        var success = 0
        for ((index, talker) in targets.withIndex()) {
            if (canceled.get() || Thread.currentThread().isInterrupted) break
            if (store.clearConversationMessages(talker)) {
                val deadline = SystemClock.elapsedRealtime() + 120_000L
                var empty = false
                while (!canceled.get() && !Thread.currentThread().isInterrupted) {
                    val remains = store.hasConversationMessagesOrNull(talker) ?: break
                    if (!remains) {
                        empty = true
                        break
                    }
                    if (SystemClock.elapsedRealtime() >= deadline || !pause(250L)) break
                }
                if (empty && !canceled.get() && !Thread.currentThread().isInterrupted) {
                    if (!deleteConversation || conversations.deleteConversation(talker)) success++
                } else {
                    HLog.e("[ConversationCleanup] 清理结果未确认，保留会话")
                }
            }
            if (index < targets.lastIndex && !canceled.get() && !pause(300L)) break
        }
        return success
    }

    private fun pause(ms: Long): Boolean = try {
        Thread.sleep(ms)
        true
    } catch (_: InterruptedException) {
        Thread.currentThread().interrupt()
        false
    }
}
