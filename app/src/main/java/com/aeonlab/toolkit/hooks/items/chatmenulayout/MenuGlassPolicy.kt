package com.aeonlab.toolkit.hooks.items.chatmenulayout

internal object MenuGlassPolicy {
    data class Region(
        val width: Int,
        val height: Int,
        val scaleX: Float,
        val scaleY: Float,
        val translateX: Float,
        val translateY: Float
    )

    // 与主题锚定壁纸保持相同的中心裁剪规则，仅计算菜单覆盖区域。
    fun wallpaperRegion(
        imageWidth: Int, imageHeight: Int,
        anchorWidth: Int, anchorHeight: Int,
        left: Int, top: Int, width: Int, height: Int
    ): Region? {
        if (imageWidth <= 0 || imageHeight <= 0 ||
            anchorWidth <= 0 || anchorHeight <= 0 ||
            width <= 0 || height <= 0 || left < 0 || top < 0) return null
        if (left.toLong() + width > anchorWidth ||
            top.toLong() + height > anchorHeight) return null
        val sx = anchorWidth.toFloat() / imageWidth
        val sy = anchorHeight.toFloat() / imageHeight
        val cover = maxOf(sx, sy)
        val fit = cover <= minOf(sx, sy) * 1.04f
        val ax = if (fit) sx else cover
        val ay = if (fit) sy else cover
        val dx = if (fit) 0f else (anchorWidth - imageWidth * cover) / 2f
        val dy = if (fit) 0f else (anchorHeight - imageHeight * cover) / 2f
        val sample = minOf(0.35f, 384f / maxOf(width, height))
        val w = (width * sample).toInt().coerceIn(1, 384)
        val h = (height * sample).toInt().coerceIn(1, 384)
        val rx = w.toFloat() / width
        val ry = h.toFloat() / height
        return Region(w, h, ax * rx, ay * ry, (dx - left) * rx, (dy - top) * ry)
    }

    fun <T : Any> card(
        root: T, items: List<T>, parent: (T) -> T?, hasBackground: (T) -> Boolean
    ): T? {
        if (items.size < 2) return null
        fun path(item: T): List<T> {
            val result = ArrayList<T>()
            var current = item
            repeat(24) {
                val next = parent(current) ?: return emptyList()
                result.add(next)
                if (next === root) return result
                current = next
            }
            return emptyList()
        }
        val paths = items.map(::path)
        return paths.first().firstOrNull { candidate ->
            paths.all { chain -> chain.any { it === candidate } } && hasBackground(candidate)
        }
    }
}
