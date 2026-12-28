package com.aeonlab.toolkit.hooks.items.chatmenulayout

import android.graphics.Color
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.aeonlab.toolkit.ui.miuix.liquid.LiquidGlassDrawable
import com.aeonlab.toolkit.ui.miuix.liquid.LiquidGlassDrawableStyle

internal object MenuGlass {
    fun apply(root: View, cells: List<View>, round: Boolean) {
        val card = MenuGlassPolicy.card(root, cells, { it.parent as? View }, { it.background != null }) ?: return
        val original = card.background ?: return
        if (original is LiquidGlassDrawable || original.isStateful || card.backgroundTintList != null) return
        if (!card.isAttachedToWindow || card.width <= 0 || card.height <= 0) return
        val label = when (val first = cells.first()) {
            is TextView -> first
            is ViewGroup -> (0 until first.childCount).map { first.getChildAt(it) }
                .filterIsInstance<TextView>().firstOrNull() ?: return
            else -> return
        }
        val dark = Color.luminance(label.currentTextColor) > 0.45f
        val radius = if (round) 20f else 14f
        fun surface(alpha: Int) = (alpha shl 24) or (if (dark) 0x20242A else 0xFAFCFF)
        val style = LiquidGlassDrawableStyle(
            glassEnabled = false, isDark = dark, blurRadiusDp = 0, glassAlpha = 90,
            refractionDp = 0, dispersion = false,
            topLeftRadiusDp = radius, topRightRadiusDp = radius,
            bottomLeftRadiusDp = radius, bottomRightRadiusDp = radius,
            topSurfaceColor = surface(242), midSurfaceColor = surface(218),
            bottomSurfaceColor = surface(232)
        )
        val effect = LiquidGlassDrawable(null, style, card.resources.displayMetrics.density)
        card.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) {
                v.removeOnAttachStateChangeListener(this)
                if (v.background === effect) replaceBackground(v, original)
            }
        })
        replaceBackground(card, effect)
    }

    private fun replaceBackground(view: View, drawable: Drawable) {
        val relative = view.isPaddingRelative
        val left = if (relative) view.paddingStart else view.paddingLeft
        val right = if (relative) view.paddingEnd else view.paddingRight
        val top = view.paddingTop
        val bottom = view.paddingBottom
        view.background = drawable
        if (relative) view.setPaddingRelative(left, top, right, bottom)
        else view.setPadding(left, top, right, bottom)
    }
}
