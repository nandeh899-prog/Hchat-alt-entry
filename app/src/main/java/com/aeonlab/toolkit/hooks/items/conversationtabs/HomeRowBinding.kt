package com.aeonlab.toolkit.hooks.items.conversationtabs

import android.content.SharedPreferences
import android.view.View
import android.view.ViewGroup
import android.widget.ListView
import com.aeonlab.toolkit.hooks.items.messagebubble.GlassFeature
import com.aeonlab.toolkit.preferences.AeonLabStorage
import com.aeonlab.toolkit.utils.HLog

internal class HomeRowBinding(
    private val root: ViewGroup,
    private val find: (ViewGroup) -> View?
) : View.OnAttachStateChangeListener, Runnable {
    private val prefs = AeonLabStorage.preferences(root.context, GlassFeature.PREFS)
    private var list: ListView? = null
    private var effect: HomeRowHighlight? = null
    private var round = false
    private var watching = false
    @Volatile private var active = false
    private val layout = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> run() }
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (active && (key == null || key == "enabled" || key == "homeRows" || key == "round")) {
            root.removeCallbacks(this)
            root.post(this)
        }
    }

    init {
        root.addOnAttachStateChangeListener(this)
        if (root.isAttachedToWindow) onViewAttachedToWindow(root)
    }

    override fun onViewAttachedToWindow(v: View) {
        if (active) return
        active = true
        prefs.registerOnSharedPreferenceChangeListener(listener)
        run()
    }

    override fun onViewDetachedFromWindow(v: View) {
        if (!active) return
        active = false
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
        root.removeCallbacks(this)
        clear()
    }

    fun close() {
        root.removeOnAttachStateChangeListener(this)
        onViewDetachedFromWindow(root)
    }

    private fun removeEffect() {
        effect?.let { list?.overlay?.remove(it) }
        list?.removeOnLayoutChangeListener(layout)
        effect = null
        list = null
    }

    private fun clear() {
        if (watching) root.removeOnLayoutChangeListener(layout)
        watching = false
        removeEffect()
    }

    override fun run() {
        if (!active) return
        runCatching {
            if (!prefs.getBoolean("enabled", false) || !prefs.getBoolean("homeRows", false)) {
                clear()
                return
            }
            if (!watching) {
                root.addOnLayoutChangeListener(layout)
                watching = true
            }
            val next = find(root) as? ListView
            val rounded = prefs.getBoolean("round", false)
            if (list !== next || round != rounded) {
                removeEffect()
                round = rounded
                if (next != null) {
                    list = next
                    next.addOnLayoutChangeListener(layout)
                    val layer = HomeRowHighlight(next, rounded)
                    effect = layer
                    next.overlay.add(layer)
                }
            }
            if (next != null) effect?.setBounds(0, 0, next.width, next.height)
        }.onFailure {
            clear()
            HLog.e("[AeonLab:HomeRows] 更新会话行高光失败", it)
        }
    }
}
