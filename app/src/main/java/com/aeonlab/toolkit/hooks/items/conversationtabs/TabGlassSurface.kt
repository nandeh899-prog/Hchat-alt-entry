package com.aeonlab.toolkit.hooks.items.conversationtabs

import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.view.View
import com.aeonlab.toolkit.ui.miuix.liquid.LiquidGlassDrawable
import com.aeonlab.toolkit.ui.miuix.liquid.LiquidGlassDrawableStyle

/** Only owns the module-created strip; never touches the underlying list. */
internal class TabGlassSurface(
    private val strip: View,
    private val prefs: SharedPreferences
) : View.OnAttachStateChangeListener, Runnable {
    private data class Style(val dark: Boolean, val glass: Boolean, val round: Boolean, val density: Float)
    private var applied: Style? = null
    private var owned: Drawable? = null
    @Volatile private var listening = false
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (listening && (key == null || key == "enabled" || key == "homeTabs" || key == "round")) {
            strip.removeCallbacks(this)
            strip.post(this)
        }
    }

    init {
        strip.addOnAttachStateChangeListener(this)
        if (strip.isAttachedToWindow) onViewAttachedToWindow(strip)
    }

    override fun onViewAttachedToWindow(v: View) {
        if (!listening) {
            listening = true
            prefs.registerOnSharedPreferenceChangeListener(listener)
        }
        refresh()
    }

    override fun onViewDetachedFromWindow(v: View) {
        if (listening) prefs.unregisterOnSharedPreferenceChangeListener(listener)
        listening = false
        strip.removeCallbacks(this)
    }

    override fun run() {
        if (listening && strip.isAttachedToWindow) refresh()
    }

    fun refresh() {
        if (strip.background !== owned) return
        val resources = strip.resources
        val dark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val glass = prefs.getBoolean("enabled", false) && prefs.getBoolean("homeTabs", false)
        val style = Style(dark, glass, glass && prefs.getBoolean("round", false), resources.displayMetrics.density)
        if (style == applied) return
        val next = if (glass) createGlass(style) else ColorDrawable(
            if (dark) 0xFF191919.toInt() else 0xFFF7F7F7.toInt()
        )
        val relative = strip.isPaddingRelative
        val left = if (relative) strip.paddingStart else strip.paddingLeft
        val right = if (relative) strip.paddingEnd else strip.paddingRight
        val top = strip.paddingTop
        val bottom = strip.paddingBottom
        strip.background = next
        if (relative) strip.setPaddingRelative(left, top, right, bottom)
        else strip.setPadding(left, top, right, bottom)
        owned = next
        applied = style
    }

    private fun createGlass(s: Style): Drawable {
        val radius = if (s.round) 20f else 14f
        fun tint(alpha: Int) = (alpha shl 24) or (if (s.dark) 0x222731 else 0xFAFCFF)
        val style = LiquidGlassDrawableStyle(
            glassEnabled = false, isDark = s.dark, blurRadiusDp = 0,
            glassAlpha = 90, refractionDp = 0, dispersion = false,
            topLeftRadiusDp = radius, topRightRadiusDp = radius,
            bottomLeftRadiusDp = radius, bottomRightRadiusDp = radius,
            topSurfaceColor = tint(242), midSurfaceColor = tint(205),
            bottomSurfaceColor = tint(228)
        )
        val inset = (2 * s.density + .5f).toInt()
        return LiquidGlassDrawable(null, style, s.density, insetPx = Rect(0, inset, 0, inset))
    }
}
