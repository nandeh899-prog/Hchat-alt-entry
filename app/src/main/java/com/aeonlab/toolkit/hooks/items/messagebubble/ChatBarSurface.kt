package com.aeonlab.toolkit.hooks.items.messagebubble

import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.view.View
import com.aeonlab.toolkit.ui.miuix.liquid.LiquidGlassDrawable
import com.aeonlab.toolkit.ui.miuix.liquid.LiquidGlassDrawableStyle
import kotlin.math.roundToInt

internal class ChatBarSurface private constructor(
    private val view: View,
    private val original: Drawable?,
    private val effect: LiquidGlassDrawable
) : View.OnAttachStateChangeListener {
    override fun onViewAttachedToWindow(v: View) = Unit
    override fun onViewDetachedFromWindow(v: View) = restore()

    fun owns(target: View?) = target === view && intact()
    fun intact() = view.isAttachedToWindow && view.background === effect
    fun restore() {
        view.removeOnAttachStateChangeListener(this)
        if (view.background === effect) replace(original)
    }

    private fun replace(next: Drawable?) {
        val relative = view.isPaddingRelative
        val left = if (relative) view.paddingStart else view.paddingLeft
        val right = if (relative) view.paddingEnd else view.paddingRight
        val top = view.paddingTop
        val bottom = view.paddingBottom
        view.background = next
        if (relative) view.setPaddingRelative(left, top, right, bottom)
        else view.setPadding(left, top, right, bottom)
    }

    companion object {
        fun applyTo(view: View, round: Boolean): ChatBarSurface? {
            val old = view.background
            if (!view.isAttachedToWindow || view.backgroundTintList != null ||
                old is LiquidGlassDrawable || old?.isStateful == true || view.clipToOutline) return null
            val density = view.resources.displayMetrics.density
            val color = (old as? ColorDrawable)?.color
            val dark = if (color != null && Color.alpha(color) > 200) {
                Color.luminance(color) < 0.35f
            } else {
                (view.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                    Configuration.UI_MODE_NIGHT_YES
            }
            val radius = if (round) 20f else 14f
            fun tint(alpha: Int) = (alpha shl 24) or (if (dark) 0x232831 else 0xFAFCFF)
            val style = LiquidGlassDrawableStyle(
                glassEnabled = false, isDark = dark, blurRadiusDp = 0,
                glassAlpha = 90, refractionDp = 0, dispersion = false,
                topLeftRadiusDp = radius, topRightRadiusDp = radius,
                bottomLeftRadiusDp = radius, bottomRightRadiusDp = radius,
                topSurfaceColor = tint(239), midSurfaceColor = tint(195),
                bottomSurfaceColor = tint(222)
            )
            val x = (6 * density).roundToInt()
            val y = (3 * density).roundToInt()
            val bg = LiquidGlassDrawable(null, style, density, insetPx = Rect(x, y, x, y))
            return ChatBarSurface(view, old, bg).also {
                view.addOnAttachStateChangeListener(it)
                it.replace(bg)
            }
        }
    }
}
