package com.aeonlab.toolkit.hooks.items.messagebubble

import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout

internal object ChatBarTargets {
    private fun View.named(suffix: String) = javaClass.name.endsWith(suffix)

    private fun ViewGroup.groups() = (0 until childCount).mapNotNull { getChildAt(it) as? ViewGroup }

    fun chat(footer: ViewGroup): ViewGroup? {
        val scroll = footer.parent as? ViewGroup ?: return null
        if (!scroll.named("ChattingScrollLayout")) return null
        if (scroll.groups().none { it !== footer && it.named("ChattingContent") }) return null
        return ((scroll.parent as? View)?.parent as? ViewGroup)
            ?.takeIf { it.javaClass.name.substringAfterLast('.') == "ChattingUILayout" }
    }

    fun top(chat: ViewGroup): ViewGroup? {
        val bar = chat.groups().singleOrNull { it.named("ActionBarContainer") } ?: return null
        return bar.groups().singleOrNull { it.named("Toolbar") }
    }

    private fun View.containsType(depth: Int, match: (View) -> Boolean): Boolean {
        if (match(this)) return true
        if (depth == 0 || this !is ViewGroup) return false
        return (0 until childCount).any { getChildAt(it).containsType(depth - 1, match) }
    }

    fun bottom(footer: ViewGroup): ViewGroup? {
        val rows = ArrayList<ViewGroup>(1)
        fun visit(group: ViewGroup, depth: Int) {
            if (depth > 8 || rows.size > 1 || group.visibility == View.GONE) return
            if (group is LinearLayout && group.orientation == LinearLayout.HORIZONTAL &&
                group.childCount >= 3 &&
                group.getChildAt(0).containsType(4) { it is ImageButton } &&
                group.getChildAt(group.childCount - 1).containsType(4) { it is ImageButton || it is Button } &&
                (1 until group.childCount - 1).any { i ->
                    group.getChildAt(i).containsType(6) { it is EditText || it.named("MMFlexEditText") }
                }
            ) {
                rows.add(group)
                return
            }
            for (i in 0 until group.childCount) {
                val child = group.getChildAt(i) as? ViewGroup ?: continue
                if (!child.named("ChatFooterBottom")) visit(child, depth + 1)
            }
        }
        visit(footer, 0)
        return rows.singleOrNull()
    }
}
