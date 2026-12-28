package com.aeonlab.toolkit.hooks.items.conversationtabs

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.view.View
import android.widget.ListView
import java.lang.ref.WeakReference

/** The list owns this overlay. Never replace row backgrounds or alter hit testing. */
internal class HomeRowHighlight(list: ListView, round: Boolean) : Drawable() {
    private val target = WeakReference(list)
    private val dp = list.resources.displayMetrics.density
    private val radius = dp * if (round) 20f else 14f
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp * .8f
    }

    override fun draw(canvas: Canvas) {
        val list = target.get() ?: return
        if (!list.isShown || list.isLayoutRequested) return
        val first = list.firstVisiblePosition
        val count = list.count
        val headers = list.headerViewsCount
        val footers = list.footerViewsCount
        val save = canvas.save()
        try {
            canvas.clipRect(list.paddingLeft, list.paddingTop,
                list.width - list.paddingRight, list.height - list.paddingBottom)
            for (i in 0 until list.childCount) {
                if (!HomeRowPolicy.eligible(first, i, count, headers, footers)) continue
                val row = list.getChildAt(i) ?: continue
                if (row.visibility != View.VISIBLE || row.alpha < .99f || row.isPressed ||
                    row.width < list.width * .8f || row.height < 42 * dp || row.height > 140 * dp ||
                    row.scaleX != 1f || row.scaleY != 1f || row.clipBounds != null) continue
                val x = row.x + 4 * dp
                val y = row.y + 2 * dp
                val right = row.x + row.width - 4 * dp
                val bottom = row.y + row.height - 2 * dp
                edge.color = 0x240E243C
                canvas.drawRoundRect(x, y, right, bottom, radius, radius, edge)
                edge.color = 0x55FFFFFF
                canvas.drawRoundRect(x + dp, y + dp, right - dp, bottom - dp, radius, radius, edge)
            }
        } finally {
            canvas.restoreToCount(save)
        }
    }
    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: ColorFilter?) = Unit
    @Deprecated("Deprecated in Android")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
