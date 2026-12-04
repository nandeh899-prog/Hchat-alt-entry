package com.aeonlab.toolkit.hooks.items.conversationgroup

/** 新导航使上一轮退出清理失效；公共聊天 API 可从后台线程取消清理。 */
internal class ConversationGroupNavigationState {
    @Volatile
    var generation: Long = 0
        private set
    @Volatile
    var pendingExit: Boolean = false
        private set

    @Synchronized
    fun beginExit(): Long {
        generation++
        pendingExit = true
        return generation
    }

    @Synchronized
    fun cancelExit() {
        generation++
        pendingExit = false
    }

    @Synchronized
    fun isCurrentExit(token: Long): Boolean = pendingExit && generation == token

    @Synchronized
    fun finishExit(token: Long) {
        if (isCurrentExit(token)) pendingExit = false
    }
}
