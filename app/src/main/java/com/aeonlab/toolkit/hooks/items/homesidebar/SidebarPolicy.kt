package com.aeonlab.toolkit.hooks.items.homesidebar

import kotlin.math.abs

internal object SidebarPolicy {
    fun entryLeft(size: Int, gap: Int, limit: Int, occupied: List<IntRange>): Int? {
        if (size <= 0 || gap < 0 || limit < size) return null
        // Android Rect 的 right 是排他边界；计算间距时不截断或溢出。
        var left = gap.toLong()
        for (span in occupied.sortedBy { it.first }) {
            if (span.last <= span.first) continue
            if (left + size + gap <= span.first) break
            left = maxOf(left, span.last.toLong() + gap)
            if (left + size > limit) return null
        }
        return if (left + size <= limit) left.toInt() else null
    }
    val labels = linkedMapOf("clock" to "日期与时间", "note" to "文字签名", "links" to "快捷入口")
    fun order(raw: String) = (raw.split(",") + labels.keys).filter { it in labels }.distinct()
}

internal class SidebarGesture {
    private var active = false
    private var x = 0f
    private var y = 0f
    fun cancel() { active = false }
    fun start(left: Float, top: Float, edge: Float, width: Float): Boolean {
        x = left
        y = top
        active = left >= edge && left < edge + width
        return active
    }
    fun step(left: Float, top: Float, pointers: Int, end: Boolean): Boolean {
        if (!active) return false
        val dx = left - x
        val dy = abs(top - y)
        if (pointers != 1 || dx < -8f || (dy > 10f && dy >= dx)) cancel()
        if (!end) return false
        val hit = active && dx >= 44f && dx > dy * 1.8f
        cancel()
        return hit
    }
}
