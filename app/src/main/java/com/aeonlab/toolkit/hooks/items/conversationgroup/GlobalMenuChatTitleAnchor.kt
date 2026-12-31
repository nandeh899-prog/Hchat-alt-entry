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
    // null 表示没有可见聊天；Scene(null) 表示聊天已可见但标题尚不可用，不能回退到首页。
    class Scene(val anchor: View?)
    private var chatRef: java.lang.ref.WeakReference<View>? = null
    private var iconRef: java.lang.ref.WeakReference<View>? = null
    private var lastMiss = -1L
    private var missHost: java.lang.ref.WeakReference<ViewGroup>? = null

    private data class HomeSlot(val width: Int, val density: Float, val cx: Int, val cy: Int)
    private var home: HomeSlot? = null
    private var positioned: java.lang.ref.WeakReference<View>? = null
    private var touchSize = 0
    private var preferred: Pair<Int, Int>? = null

    fun rememberHome(host: ViewGroup, x: Int, y: Int, size: Int) {
        if (host.width <= 0 || x < host.width / 2 || x + size > host.width || y < 0) return
        val next = HomeSlot(host.width, host.resources.displayMetrics.density, x + size / 2, y + size / 2)
        if (next != home) {
            home = next
            invalidate()
        }
    }

    fun preferredPosition(icon: View, size: Int): Pair<Int, Int>? =
        if (positioned?.get() === icon && touchSize == size) preferred else null

    fun invalidate() {
        positioned = null
        preferred = null
        chatRef = null
        iconRef = null
        missHost = null
        lastMiss = -1L
    }

    private fun visibleIn(view: View, host: ViewGroup): Boolean {
        if (!view.isAttachedToWindow || !view.isShown || view.width <= 0 || view.height <= 0) return false
        var node: View? = view
        while (node != null) {
            if (node.alpha <= 0f) return false
            if (node === host) return view.getGlobalVisibleRect(android.graphics.Rect())
            node = node.parent as? View
        }
        return false
    }

    private fun aligns(chat: View, candidate: View, host: ViewGroup): Boolean {
        val bounds = android.graphics.Rect()
        val title = android.graphics.Rect()
        return visibleIn(candidate, host) && chat.getGlobalVisibleRect(bounds) &&
            candidate.getGlobalVisibleRect(title) && title.left >= bounds.left &&
            title.right <= bounds.right &&
            kotlin.math.abs(title.bottom - bounds.top) <= (80 * host.resources.displayMetrics.density).toInt()
    }

    fun scene(host: ViewGroup, now: Long, groupWindow: Boolean = false): Scene? {
        val oldChat = chatRef?.get()
        val oldIcon = iconRef?.get()
        if (oldChat != null && visibleIn(oldChat, host) && oldIcon != null &&
            oldIcon.isClickable && visibleIn(oldIcon, host)) {
            // 属性动画不一定触发布局。保留缓存以便归位当帧恢复，不重新遍历窗口。
            return Scene(oldIcon.takeIf { aligns(oldChat, it, host) })
        }
        if (missHost?.get() === host && now - lastMiss in 0L..79L) {
            return if (oldChat != null && visibleIn(oldChat, host)) Scene(null) else null
        }
        var remaining = 2048
        fun find(v: View): View? {
            if (--remaining < 0 || !v.isShown || v.alpha <= 0f) return null
            if (v.javaClass.simpleName == "ChattingUILayout" && visibleIn(v, host)) return v
            if (v is ViewGroup) {
                for (i in v.childCount - 1 downTo 0) {
                    if (remaining <= 0) break
                    find(v.getChildAt(i))?.let { return it }
                }
            }
            return null
        }
        val chat = find(host)
        val icon = if (chat == null) null else resolve(host, if (groupWindow) chat else null)?.takeIf { aligns(chat, it, host) }
        chatRef = chat?.let { java.lang.ref.WeakReference(it) }
        iconRef = icon?.let { java.lang.ref.WeakReference(it) }
        missHost = if (icon == null) java.lang.ref.WeakReference(host) else null
        lastMiss = now
        return if (chat == null) null else Scene(icon)
    }

    fun resolve(host: ViewGroup, groupChat: View? = null): View? {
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
        // The covered conversation list may retain a separate action bar.
        // Only a unique visible return inside the active chat wins a tie.
        if (budget >= 0 && groupChat != null && returns.size > 1) {
            val visible = returns.filter { visibleIn(it, host) }
            val own = visible.filter { back ->
                var node: View? = back
                while (node != null && node !== host && node !== groupChat) {
                    node = node.parent as? View
                }
                node === groupChat
            }
            returns.clear()
            returns.addAll(if (own.isNotEmpty()) own else visible)
        }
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
                fun clear(x: Int, y: Int): Boolean = texts.none { text ->
                    val pos = IntArray(2).also(text::getLocationOnScreen)
                    pos[0] < x + size && pos[0] + text.width > x &&
                        pos[1] < y + size && pos[1] + text.height > y
                }
                positioned = null
                preferred = null
                val slot = home
                if (slot != null && slot.width == host.width && slot.density == density) {
                    val x = hostXY[0] + slot.cx - size / 2
                    val y = hostXY[1] + slot.cy - size / 2
                    if (x >= maxOf(xy[0], backXY[0] + back.width) && x + size <= at[0] &&
                        y >= xy[1] && y + size <= xy[1] + group.height && clear(x, y)) {
                        positioned = java.lang.ref.WeakReference(anchor)
                        touchSize = size
                        preferred = (x - hostXY[0]) to (y - hostXY[1])
                        return anchor
                    }
                }
                if (!clear(left, top)) return null
                return anchor
            }
            bar = group.parent as? ViewGroup
        }
        return null
    }
}
