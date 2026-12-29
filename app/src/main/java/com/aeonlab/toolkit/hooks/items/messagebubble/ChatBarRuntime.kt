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
        private var tree: android.view.ViewTreeObserver? = null
        private var dirty = false
        private var bottomRound = false
        private val layout = android.view.ViewTreeObserver.OnGlobalLayoutListener { dirty = true }
        private val beforeDraw = android.view.ViewTreeObserver.OnPreDrawListener {
            if (!disposed && !closed && (dirty || bottom?.intact() == false) &&
                footer.isAttachedToWindow && footer.isShown) {
                dirty = false
                syncBottom()
            }
            true
        }
        private fun unwatch() {
            tree?.takeIf { it.isAlive }?.let {
                it.removeOnGlobalLayoutListener(layout)
                it.removeOnPreDrawListener(beforeDraw)
            }
            tree = null
            dirty = false
        }
        private fun watch() {
            val current = footer.viewTreeObserver
            if (!current.isAlive || tree === current) return
            unwatch()
            tree = current
            current.addOnGlobalLayoutListener(layout)
            current.addOnPreDrawListener(beforeDraw)
            dirty = true
        }
        private fun syncBottom() {
            runCatching {
                val target = if (ChatBarTargets.chat(footer) != null)
                    ChatBarTargets.bottom(footer) else null
                if (bottom?.owns(target) == true) return
                val previous = bottom
                bottom = null
                previous?.restore()
                if (target != null) bottom = ChatBarSurface.applyTo(target, bottomRound)
            }.onFailure {
                unwatch()
                logger("聊天输入栏布局同步失败", it)
            }
        }
        override fun onViewAttachedToWindow(v: View) = Unit
        override fun onViewDetachedFromWindow(v: View) = dispose()
        override fun run() = refresh()

        private fun clear() {
            unwatch()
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
                val round = prefs.getBoolean("round", false)
                if (showTop) {
                    val chat = ChatBarTargets.chat(footer)
                    if (chat != null) top = ChatBarTargets.top(chat)?.let { ChatBarSurface.applyTo(it, round) }
                }
                if (showBottom) {
                    bottomRound = round
                    watch()
                    syncBottom()
                }
            }.onFailure {
                clear()
                logger("聊天悬浮栏应用失败", it)
            }
        }
    }
}
