package com.aeonlab.toolkit.hooks.items.messagebubble

import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import java.lang.ref.WeakReference
import java.util.WeakHashMap

internal class ChatBarRuntime(
    private val prefs: SharedPreferences,
    private val logger: (String, Throwable?) -> Unit
) {
    private val main = Handler(Looper.getMainLooper())
    private val bindings = WeakHashMap<ViewGroup, WeakReference<Binding>>()
    @Volatile private var closed = false
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == null || key in setOf("enabled", "round", "chatTop", "chatBottom")) {
            main.post {
                if (!closed) bindings.values.mapNotNull { it.get() }.forEach { it.refresh() }
            }
        }
    }

    init { prefs.registerOnSharedPreferenceChangeListener(listener) }

    fun attach(footer: ViewGroup) {
        if (closed || bindings[footer]?.get() != null) return
        val binding = Binding(footer)
        bindings[footer] = WeakReference(binding)
        footer.addOnAttachStateChangeListener(binding)
        footer.post(binding)
    }

    fun close() {
        closed = true
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
        main.post { bindings.values.mapNotNull { it.get() }.forEach { it.dispose() } }
    }

    private inner class Binding(private val footer: ViewGroup) : View.OnAttachStateChangeListener, Runnable {
        private var top: ChatBarSurface? = null
        private var bottom: ChatBarSurface? = null
        private var disposed = false

        override fun onViewAttachedToWindow(v: View) = Unit
        override fun onViewDetachedFromWindow(v: View) = dispose()
        override fun run() = refresh()

        private fun clear() {
            val previous = listOfNotNull(top, bottom)
            top = null
            bottom = null
            previous.forEach { surface ->
                runCatching { surface.restore() }.onFailure { logger("聊天悬浮栏恢复失败", it) }
            }
        }

        fun dispose() {
            if (disposed) return
            disposed = true
            footer.removeCallbacks(this)
            footer.removeOnAttachStateChangeListener(this)
            bindings.remove(footer)
            clear()
        }

        fun refresh() {
            if (disposed || closed || !footer.isAttachedToWindow) return
            clear()
            runCatching {
                if (!prefs.getBoolean("enabled", false)) return
                val showTop = prefs.getBoolean("chatTop", false)
                val showBottom = prefs.getBoolean("chatBottom", false)
                if (!showTop && !showBottom) return
                val chat = ChatBarTargets.chat(footer) ?: return
                val round = prefs.getBoolean("round", false)
                if (showTop) top = ChatBarTargets.top(chat)?.let { ChatBarSurface.applyTo(it, round) }
                if (showBottom) bottom = ChatBarTargets.bottom(footer)?.let { ChatBarSurface.applyTo(it, round) }
            }.onFailure {
                clear()
                logger("聊天悬浮栏应用失败", it)
            }
        }
    }
}
