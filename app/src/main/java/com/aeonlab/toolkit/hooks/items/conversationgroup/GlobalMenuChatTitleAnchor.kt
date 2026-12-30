package com.aeonlab.toolkit.hooks.items.conversationgroup

import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView

/**
 * Conservative structural candidate for the observed return-bearing chat title bar.
 * No obfuscated resource IDs, content descriptions, reflection, or floating-bar dependency.
 * Ambiguity and insufficient room fail closed. This is not a chat lifecycle detector.
 */
internal object GlobalMenuChatTitleAnchor {
    fun resolve(host: ViewGroup): View? {
        if (!host.isAttachedToWindow || !host.isShown || host.width <= 0) return null
        val returns = ArrayList<View>()
        var budget = 2048
        fun visit(view: View) {
            if (--budget < 0 || !view.isShown || !view.isAttachedToWindow) return
            val name = if (view.id == View.NO_ID) "" else runCatching {
                view.resources.getResourceEntryName(view.id)
            }.getOrDefault("")
            if (name == "actionbar_up_indicator") returns.add(view)
            if (view is ViewGroup) {
                for (index in 0 until view.childCount) {
                    if (budget < 0) break
                    visit(view.getChildAt(index))
                }
            }
        }
        visit(host)
        if (budget < 0 || returns.size != 1) return null
        val back = returns.single()
        val hostXY = IntArray(2).also(host::getLocationOnScreen)
        val density = host.resources.displayMetrics.density
        var bar = back.parent as? ViewGroup
        repeat(6) {
            val group = bar ?: return null
            if (group === host) return null
            val xy = IntArray(2).also(group::getLocationOnScreen)
            if (group.width >= host.width * 3 / 4) {
                // Never ascend through a full-screen content/decor container.
                if (group.height < (24 * density).toInt() ||
                    group.height > (80 * density).toInt() ||
                    xy[1] < hostXY[1] || xy[1] > hostXY[1] + (160 * density).toInt()) return null
                val icons = ArrayList<View>()
                val texts = ArrayList<TextView>()
                var titleBudget = 128
                fun collect(view: View) {
                    if (--titleBudget < 0 || !view.isShown || !view.isAttachedToWindow) return
                    val at = IntArray(2).also(view::getLocationOnScreen)
                    if (view is ImageView && view.isClickable && view.width > 0 &&
                        view.height > 0 && at[0] >= xy[0] + group.width / 2 &&
                        at[0] + view.width <= xy[0] + group.width &&
                        at[1] >= xy[1] && at[1] + view.height <= xy[1] + group.height) {
                        icons.add(view)
                    }
                    if (view is TextView && !view.text.isNullOrEmpty()) texts.add(view)
                    if (view is ViewGroup) {
                        for (index in 0 until view.childCount) {
                            if (titleBudget < 0) break
                            collect(view.getChildAt(index))
                        }
                    }
                }
                collect(group)
                if (titleBudget < 0 || icons.size != 1) return null
                val anchor = icons.single()
                val container = anchor.parent as? View ?: return null
                val at = IntArray(2).also(container::getLocationOnScreen)
                val height = if (container.height > 0) container.height else anchor.height
                val size = (height * 0.5f).toInt().coerceAtLeast((density * 20).toInt())
                val left = at[0] - size
                val top = at[1] + (height - size) / 2
                val backXY = IntArray(2).also(back::getLocationOnScreen)
                if (left < backXY[0] + back.width || left < xy[0] ||
                    left + size > xy[0] + group.width ||
                    top < xy[1] || top + size > xy[1] + group.height) return null
                for (text in texts) {
                    val textXY = IntArray(2).also(text::getLocationOnScreen)
                    if (textXY[0] < left + size && textXY[0] + text.width > left &&
                        textXY[1] < top + size && textXY[1] + text.height > top) return null
                }
                return anchor
            }
            bar = group.parent as? ViewGroup
        }
        return null
    }
}
