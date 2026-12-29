package com.aeonlab.toolkit.hooks.items.conversationtabs

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.ViewGroup
import java.util.IdentityHashMap

/** Main thread. The visible set is rebuilt before drawing, never during dispatch. */
internal class HomeCardRows {
    private class Slot(val card: HomeGlassCard) {
        var x = 0
        var y = 0
        var seen = 0L
    }
    private val slots = IdentityHashMap<ViewGroup, Slot>()
    private val origin = IntArray(2)
    private val pos = IntArray(2)
    private var frame = 0L
    private var list: ViewGroup? = null
    private var image: Bitmap? = null
    private var dark = false
    private var round = false
    private var width = 0
    private var height = 0
    private var density = 0f

    fun clear() {
        for (row in slots.keys) row.invalidate()
        slots.clear()
        list = null
        image = null
    }

    fun sync(decor: ViewGroup, target: ViewGroup, sample: Bitmap?, night: Boolean, rounded: Boolean) {
        val dp = decor.resources.displayMetrics.density
        if (list !== target || image !== sample || dark != night || round != rounded ||
            width != decor.width || height != decor.height || density != dp) {
            clear()
            list = target
            image = sample
            dark = night
            round = rounded
            width = decor.width
            height = decor.height
            density = dp
        }
        frame++
        decor.getLocationInWindow(origin)
        for (i in 0 until minOf(target.childCount, 64)) {
            val row = HomePageTargets.row(target, i, dp) ?: continue
            row.getLocationInWindow(pos)
            val x = pos[0] - origin[0]
            val y = pos[1] - origin[1]
            val slot = slots.getOrPut(row) { Slot(HomeGlassCard(dp, night, rounded, sample)) }
            if (slot.seen == 0L || (sample != null && (slot.x != x || slot.y != y))) row.invalidate()
            slot.x = x
            slot.y = y
            slot.seen = frame
        }
        val it = slots.entries.iterator()
        while (it.hasNext()) {
            val entry = it.next()
            if (entry.value.seen != frame) {
                entry.key.invalidate()
                it.remove()
            }
        }
    }

    fun draw(row: ViewGroup, canvas: Canvas) {
        val slot = slots[row] ?: return
        if (row.parent !== list || row.isPressed || !row.isShown || !row.isAttachedToWindow) return
        slot.card.draw(canvas, row.width, row.height, slot.x.toFloat(), slot.y.toFloat(), width, height)
    }
}
