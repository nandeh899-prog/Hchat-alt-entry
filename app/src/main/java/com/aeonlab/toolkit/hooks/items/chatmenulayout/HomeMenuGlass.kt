package com.aeonlab.toolkit.hooks.items.chatmenulayout

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView

internal object HomeMenuGlass {
    private fun activity(context: Context): Activity? {
        var current = context
        repeat(12) {
            val candidate = current
            if (candidate is Activity) return candidate
            current = (candidate as? ContextWrapper)?.baseContext ?: return null
        }
        return null
    }

    fun apply(root: View, round: Boolean, allowWallpaper: () -> Boolean) {
        if (!root.isShown || !root.isAttachedToWindow) return
        val owner = activity(root.context) ?: return
        if (owner.isFinishing || owner.isDestroyed) return
        val decor = owner.window.decorView
        if (root.applicationWindowToken != decor.applicationWindowToken) return
        val origin = IntArray(2)
        val pos = IntArray(2)
        decor.getLocationOnScreen(origin)
        root.getLocationOnScreen(pos)
        if (!HomeMenuPolicy.eligible(owner.javaClass.name, decor.width, decor.height,
                pos[0] - origin[0], pos[1] - origin[1], root.width)) return

        val labels = ArrayList<String>()
        val targets = ArrayList<TextView>()
        var budget = 128
        fun visit(v: View, depth: Int): Boolean {
            if (--budget < 0 || depth > 16) return false
            if (v.visibility != View.VISIBLE) return true
            if (v is TextView) {
                val text = v.text?.toString()?.trim().orEmpty()
                if (text.isNotEmpty()) labels.add(text)
                if (HomeMenuPolicy.known(text)) targets.add(v)
                return labels.size <= 12
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) {
                if (!visit(v.getChildAt(i), depth + 1)) return false
            }
            return true
        }
        if (visit(root, 0) && HomeMenuPolicy.matches(labels)) {
            MenuGlass.apply(root, targets, round, allowWallpaper)
        }
    }
}
