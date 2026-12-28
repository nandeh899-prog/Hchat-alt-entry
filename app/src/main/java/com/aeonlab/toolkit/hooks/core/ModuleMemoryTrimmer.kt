package com.aeonlab.toolkit.hooks.core

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import com.aeonlab.toolkit.hooks.api.message.WeChatMessageApi
import com.aeonlab.toolkit.hooks.items.conversationtabs.ConversationTabsRuntime
import com.aeonlab.toolkit.hooks.items.customfriendavatar.CustomFriendAvatarStore
import com.aeonlab.toolkit.hooks.items.customnotify.CustomNotificationRuntime
import com.aeonlab.toolkit.hooks.items.keywordnotify.KeywordNotificationRuntime
import com.aeonlab.toolkit.ui.miuix.AvatarMemoryCache
import com.aeonlab.toolkit.utils.HLog

/** Process lifetime. Clear only rebuildable references; never recycle displayed images. */
internal object ModuleMemoryTrimmer : ComponentCallbacks2 {
    private var installed = false

    @JvmStatic @Synchronized
    fun install(context: Context) {
        if (installed) return
        runCatching {
            val app = (context as? Application) ?: (context.applicationContext as? Application) ?: return
            app.registerComponentCallbacks(this)
            installed = true
        }.onFailure { HLog.e("注册缓存回收回调失败", it) }
    }

    override fun onConfigurationChanged(newConfig: Configuration) = Unit
    override fun onLowMemory() = trim(true)
    override fun onTrimMemory(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            trim(level != ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
        }
    }

    private inline fun release(action: () -> Unit) {
        runCatching(action).onFailure { HLog.e("缓存回收失败", it) }
    }

    private fun trim(full: Boolean) {
        release { AvatarMemoryCache.clear() }
        release { WeChatMessageApi.clearThumbCache() }
        if (!full) return
        release { ConversationTabsRuntime.clearBitmapCache() }
        release { CustomNotificationRuntime.clearAvatarCache() }
        release { KeywordNotificationRuntime.clearAvatarCache() }
        release { CustomFriendAvatarStore.clearCache() }
    }
}
