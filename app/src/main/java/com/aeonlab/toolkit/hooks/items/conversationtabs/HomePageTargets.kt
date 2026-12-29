package com.aeonlab.toolkit.hooks.items.conversationtabs

import android.view.View
import android.view.ViewGroup
import android.widget.ListView

/** Only invoked for the LauncherUI decor. Stop at nested lists and pagers. */
internal object HomePageTargets {
    private fun pagerName(v: View): Boolean {
        val name = v.javaClass.name
        return name == "com.tencent.mm.ui.base.CustomViewPager" ||
            (name.startsWith("com.tencent.mm.") && name.endsWith(".MMViewPager"))
    }

    private fun listType(v: ViewGroup): Boolean {
        if (v is ListView) return true
        var c: Class<*>? = v.javaClass
        while (c != null && c !== ViewGroup::class.java) {
            if (c.name.endsWith(".RecyclerView") || c.name.endsWith(".ConversationRecyclerView")) return true
            c = c.superclass
        }
        return false
    }

    fun find(root: ViewGroup, pager: Boolean): ViewGroup? {
        var remaining = 420
        var best: ViewGroup? = null
        var area = 0L
        fun visit(v: ViewGroup, depth: Int) {
            if (--remaining < 0 || depth > 18 || v.visibility != View.VISIBLE || v.alpha < .1f) return
            val name = v.javaClass.name
            if (name.contains("Chatting") || name.contains("ChatFooter")) return
            val isPager = pagerName(v)
            if (isPager || listType(v)) {
                if (isPager != pager || v.childCount == 0 || v.width < root.width * .76f ||
                    v.height < root.height * .38f || !v.isShown) return
                val score = v.width.toLong() * v.height
                if (score > area) { best = v; area = score }
                return
            }
            if (name.contains("ViewPager")) return
            for (i in 0 until v.childCount) {
                if (remaining <= 0) break
                visit(v.getChildAt(i) as? ViewGroup ?: continue, depth + 1)
            }
        }
        if (root.width > 0 && root.height > 0) visit(root, 0)
        return best
    }

    fun page(pager: ViewGroup): ViewGroup? {
        if (!pager.isShown || pager.width <= 0) return null
        var result: ViewGroup? = null
        var overlap = pager.width * .5f
        for (i in 0 until pager.childCount) {
            val child = pager.getChildAt(i) as? ViewGroup ?: continue
            if (!child.isShown || child.alpha < .1f || child.height < pager.height * .45f) continue
            val left = child.x - pager.scrollX
            val visible = minOf(left + child.width, pager.width.toFloat()) - maxOf(0f, left)
            if (visible > overlap) { overlap = visible; result = child }
        }
        return result
    }

    fun row(list: ViewGroup, index: Int, density: Float): ViewGroup? {
        if (index !in 0 until list.childCount) return null
        if (list is ListView && !HomeRowPolicy.eligible(list.firstVisiblePosition, index,
                list.count, list.headerViewsCount, list.footerViewsCount)) return null
        val row = list.getChildAt(index) as? ViewGroup ?: return null
        if (row.childCount == 0 || row.visibility != View.VISIBLE || row.alpha < .99f ||
            row.width < list.width * .8f || row.height < 40 * density || row.height > 156 * density ||
            row.scaleX != 1f || row.scaleY != 1f || row.clipBounds != null ||
            row.y + row.height <= 0 || row.y >= list.height || row.isPressed ||
            row.javaClass.name.contains("Chatting") || listType(row) || pagerName(row)) return null
        return row
    }
}
