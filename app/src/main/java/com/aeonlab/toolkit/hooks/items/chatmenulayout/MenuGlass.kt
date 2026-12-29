package com.aeonlab.toolkit.hooks.items.chatmenulayout

import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.aeonlab.toolkit.ui.miuix.liquid.LiquidGlassDrawable
import com.aeonlab.toolkit.ui.miuix.liquid.LiquidGlassDrawableStyle

internal object MenuGlass {
    fun apply(root: View, cells: List<View>, round: Boolean, allowWallpaper: () -> Boolean) {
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
        val density = card.resources.displayMetrics.density
        fun material(bitmap: android.graphics.Bitmap?): LiquidGlassDrawable {
            val sampled = bitmap != null
            fun surface(alpha: Int, darkColor: Int, lightColor: Int) =
                (alpha shl 24) or (if (dark) darkColor else lightColor)
            val style = LiquidGlassDrawableStyle(
                glassEnabled = sampled, isDark = dark, blurRadiusDp = 10, glassAlpha = 80,
                refractionDp = if (sampled) 6 else 0, dispersion = sampled,
                topLeftRadiusDp = radius, topRightRadiusDp = radius,
                bottomLeftRadiusDp = radius, bottomRightRadiusDp = radius,
                topSurfaceColor = surface(if (sampled) 158 else 236, 0x455264, 0xFFFFFF),
                midSurfaceColor = surface(if (sampled) 128 else 216, 0x293443, 0xEAF2FF),
                bottomSurfaceColor = surface(if (sampled) 150 else 230, 0x384557, 0xF8FBFF),
                borderWidthDp = 1.05f
            )
            return LiquidGlassDrawable(null, style, density, staticBackdrop = bitmap)
        }
        val initial = material(null)
        var owned: Drawable? = initial
        val rows = LinkedHashMap<View, Pair<Drawable, Drawable>>()
        card.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) {
                v.removeOnAttachStateChangeListener(this)
                val previous = owned
                owned = null
                for ((row, pair) in rows) {
                    if (row.background === pair.second) replaceBackground(row, pair.first)
                }
                rows.clear()
                if (previous != null && v.background === previous) replaceBackground(v, original)
            }
        })
        replaceBackground(card, initial)
        if (dark) clearDarkRows(card, cells, rows)
        if (allowWallpaper()) {
            MenuWallpaper.request(card) { target, bitmap ->
                if (owned === initial && target.background === initial && allowWallpaper()) {
                    val rendered = material(bitmap)
                    owned = rendered
                    replaceBackground(target, rendered)
                }
            }
        }
    }

    // 只处理已确认的菜单项到卡片之间的深色纯色底，不遍历图标、分隔线或弹窗外层。
    private fun clearDarkRows(
        card: View, cells: List<View>, rows: MutableMap<View, Pair<Drawable, Drawable>>
    ) {
        for (cell in cells) {
            var current: View = cell
            var depth = 0
            while (current !== card && depth++ < 24) {
                val bg = current.background as? ColorDrawable
                if (current is ViewGroup && bg != null && !bg.isStateful &&
                    current.backgroundTintList == null && Color.alpha(bg.color) >= 230 &&
                    Color.luminance(bg.color) < 0.15f && current !in rows) {
                    val transparent = ColorDrawable(0)
                    rows[current] = bg to transparent
                    replaceBackground(current, transparent)
                }
                current = current.parent as? View ?: break
            }
        }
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
