package com.aeonlab.toolkit.hooks.items.conversationtabs

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import com.aeonlab.toolkit.ui.miuix.liquid.BackdropViewport
import com.aeonlab.toolkit.ui.miuix.liquid.LiquidGlassDrawable
import com.aeonlab.toolkit.ui.miuix.liquid.LiquidGlassDrawableStyle
import kotlin.math.roundToInt

/** Row-local drawing only. The owner supplies one already blurred sample per window.
 * Never draw this material over children or capture a host view as a backdrop. */
internal class HomeGlassCard(
    density: Float,
    dark: Boolean,
    rounded: Boolean,
    private val sample: Bitmap?
) {
    private val viewport = BackdropViewport()
    private val dx = (4f * density).roundToInt().coerceAtLeast(1)
    private val dy = (2f * density).roundToInt().coerceAtLeast(1)
    private val radius = if (rounded) 20f else 14f
    private val radiusPx = radius * density
    private val shadowOffset = density * .85f
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (dark) 0x33000000 else 0x1A102440
    }
    private val material: LiquidGlassDrawable

    init {
        val sampled = sample != null
        fun tint(alpha: Int, night: Int, day: Int): Int =
            (alpha shl 24) or (if (dark) night else day)
        val style = LiquidGlassDrawableStyle(
            glassEnabled = sampled,
            isDark = dark,
            blurRadiusDp = 10,
            glassAlpha = 80,
            refractionDp = if (sampled) 5 else 0,
            dispersion = sampled,
            topLeftRadiusDp = radius,
            topRightRadiusDp = radius,
            bottomLeftRadiusDp = radius,
            bottomRightRadiusDp = radius,
            topSurfaceColor = tint(if (sampled) 164 else 220, 0x445266, 0xFFFFFF),
            midSurfaceColor = tint(if (sampled) 134 else 188, 0x202C3C, 0xE2EEFF),
            bottomSurfaceColor = tint(if (sampled) 156 else 212, 0x334153, 0xF7FBFF),
            borderWidthDp = 1.05f
        )
        material = LiquidGlassDrawable(
            null, style, density, staticBackdrop = sample, viewport = viewport
        )
    }

    /** left/top are relative to the sampled decor, not to the scrolling list. */
    fun draw(
        canvas: Canvas, width: Int, height: Int,
        left: Float, top: Float, windowWidth: Int, windowHeight: Int
    ) {
        if (width <= dx * 2 || height <= dy * 2 || sample?.isRecycled == true) return
        if (!viewport.update(windowWidth, windowHeight, left + dx, top + dy)) return
        val right = width - dx
        val bottom = height - dy
        val saved = canvas.save()
        try {
            canvas.clipRect(0, 0, width, height)
            canvas.drawRoundRect(
                dx.toFloat(), dy + shadowOffset, right.toFloat(), bottom + shadowOffset,
                radiusPx, radiusPx, shadow
            )
            material.setBounds(dx, dy, right, bottom)
            material.draw(canvas)
        } finally {
            canvas.restoreToCount(saved)
        }
    }
}
