package com.aeonlab.toolkit.hooks.items.homesidebar

import android.app.Activity
import android.content.SharedPreferences
import android.graphics.Rect
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.TextView
import com.aeonlab.toolkit.ui.miuix.MiuixSettingsPage
import com.aeonlab.toolkit.utils.HLog

internal class SidebarEntry(
    val activity: Activity,
    private val root: FrameLayout,
    private val prefs: SharedPreferences,
    private val ready: () -> Boolean,
    private val open: () -> Unit
) : Runnable, ViewTreeObserver.OnGlobalLayoutListener {
    private val density = root.resources.displayMetrics.density
    private fun dp(value: Int) = (density * value + .5f).toInt()
    private val size = dp(40)
    private val barId = root.resources.getIdentifier("ei", "id", "com.tencent.mm")
    private val plusId = root.resources.getIdentifier("jga", "id", "com.tencent.mm")
    private var closed = false
    private var watching: ViewTreeObserver? = null
    private val focus = ViewTreeObserver.OnWindowFocusChangeListener { schedule() }
    private val button = TextView(activity).apply {
        text = "☰"
        textSize = 21f
        gravity = Gravity.CENTER
        contentDescription = "打开负一屏"
        visibility = View.INVISIBLE
        setOnClickListener {
            runCatching { if (!closed && enabled() && position()) open() }
                .onFailure { HLog.e("[SidebarEntry] 打开失败", it) }
        }
    }
    private fun enabled() = prefs.getBoolean("enabled", false) && prefs.getBoolean("titleEntry", true)
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == null || key == "enabled" || key == "titleEntry") schedule()
    }
    init {
        prefs.registerOnSharedPreferenceChangeListener(listener)
        schedule()
    }
    private fun schedule() {
        root.removeCallbacks(this)
        if (!closed) root.post(this)
    }
    override fun onGlobalLayout() = schedule()
    private fun remove() {
        watching?.takeIf { it.isAlive }?.removeOnGlobalLayoutListener(this)
        watching?.takeIf { it.isAlive }?.removeOnWindowFocusChangeListener(focus)
        watching = null
        if (button.parent === root) root.removeView(button)
    }
    fun close() {
        if (closed) return
        closed = true
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
        root.removeCallbacks(this)
        remove()
    }
    override fun run() {
        if (closed) return
        runCatching {
            if (!enabled()) { remove(); return }
            if (watching?.isAlive != true) {
                watching = root.viewTreeObserver.also { it.addOnGlobalLayoutListener(this); it.addOnWindowFocusChangeListener(focus) }
            }
            if (button.parent == null) root.addView(button,
                FrameLayout.LayoutParams(size, size, Gravity.TOP or Gravity.LEFT))
            button.visibility = if (position()) View.VISIBLE else View.INVISIBLE
        }.onFailure {
            button.visibility = View.INVISIBLE
            HLog.e("[SidebarEntry] 更新失败", it)
        }
    }

    private fun position(): Boolean {
        if (!root.isAttachedToWindow || !ready() || MiuixSettingsPage.isShowing(activity)) return false
        if (barId == 0 || plusId == 0) return false
        val bar = root.findViewById<View>(barId) as? ViewGroup ?: return false
        val plus = bar.findViewById<View>(plusId) ?: return false
        val anchor = Rect()
        if (!plus.isShown || !plus.getGlobalVisibleRect(anchor) || anchor.centerX() < root.width / 2) return false
        val y = anchor.centerY() - size / 2
        if (y < 0 || y > root.height / 5) return false
        val rootOrigin = IntArray(2)
        root.getLocationInWindow(rootOrigin)
        val occupied = mutableListOf<IntRange>()
        var budget = 96
        fun collect(v: View) {
            if (--budget < 0 || !v.isShown || v.alpha < .1f) return
            if (v is ViewGroup && (v === bar || !v.isClickable)) {
                for (i in 0 until v.childCount) collect(v.getChildAt(i))
                return
            }
            val rect = Rect()
            if (!v.getGlobalVisibleRect(rect) || rect.bottom <= y || rect.top >= y + size) return
            if (v is TextView && !v.isClickable && v.text.isNotEmpty()) {
                val layout = v.layout
                if (layout != null && layout.lineCount == 1) {
                    val origin = IntArray(2)
                    v.getLocationInWindow(origin)
                    val start = origin[0] - rootOrigin[0] + v.totalPaddingLeft - v.scrollX
                    rect.left = start + layout.getLineLeft(0).toInt()
                    rect.right = start + layout.getLineRight(0).toInt() + 1
                }
            } else if (!v.isClickable && v !is android.widget.ImageView && v.background == null) return
            occupied.add(rect.left..rect.right)
        }
        collect(bar)
        if (budget < 0) return false
        val left = SidebarPolicy.entryLeft(size, dp(4), root.width / 2, occupied) ?: return false
        val night = (activity.resources.configuration.uiMode and 48) == 32
        val ink = if (night) android.graphics.Color.WHITE else android.graphics.Color.rgb(27, 30, 36)
        if (button.currentTextColor != ink) button.setTextColor(ink)
        button.x = left.toFloat()
        button.y = y.toFloat()
        return true
    }
}
