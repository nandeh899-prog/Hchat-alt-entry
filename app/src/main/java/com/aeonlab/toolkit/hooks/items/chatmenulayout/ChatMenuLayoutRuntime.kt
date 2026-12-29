package com.aeonlab.toolkit.hooks.items.chatmenulayout

import android.graphics.Color
import com.aeonlab.toolkit.preferences.AeonLabStorage
import com.aeonlab.toolkit.hooks.items.messagebubble.GlassFeature
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import com.aeonlab.toolkit.hooks.core.FeatureContext
import com.aeonlab.toolkit.xposed.compat.XC_MethodHook
import com.aeonlab.toolkit.xposed.compat.XC_MethodHook.MethodHookParam
import com.aeonlab.toolkit.hooks.core.HookRegistry
import com.aeonlab.toolkit.utils.HLog

/** 聊天长按菜单布局：重排行列、限制可见行数并整体缩放。 */
internal class ChatMenuLayoutRuntime(
    private val context: FeatureContext,
    private val logger: (String, Throwable?) -> Unit
) {
    private val prefs = ChatMenuLayoutSettings.preferences(context.hostContext())
    private val glass = AeonLabStorage.preferences(context.hostContext(), GlassFeature.PREFS)
    private fun menuGlass() = glass.getBoolean("enabled", false) && glass.getBoolean("menu", false)
    private fun homeGlass() = glass.getBoolean("enabled", false) && glass.getBoolean("homeMenu", false)
    @Volatile private var installed = false
    private val appliedSignatures = java.util.WeakHashMap<View, String>()

    fun install(): Boolean {
        if (installed) return true
        var count = 0
        runCatching {
            val clazz = Class.forName("android.widget.PopupWindow")
            clazz.declaredMethods.filter {
                it.name == "showAtLocation" || it.name == "showAsDropDown"
            }.forEach { method ->
                runCatching {
                    HookRegistry.get().hook(method, object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam) {
                            if (!ChatMenuLayoutSettings.isEnabled(prefs) && !menuGlass() && !homeGlass()) return
                            val popup = param.thisObject as? PopupWindow ?: return
                            val content = popup.contentView ?: return
                            content.postDelayed({
                                runCatching inspect@{
                                    if (!popup.isShowing || popup.contentView !== content) return@inspect
                                    if ((ChatMenuLayoutSettings.isEnabled(prefs) || menuGlass()) && isChatMenu(content)) {
                                        if (ChatMenuLayoutSettings.isEnabled(prefs)) applyLayout(popup, content)
                                        if (menuGlass() && content.isAttachedToWindow) {
                                            val cells = ArrayList<View>()
                                            walk(content) { if (it.isShown && isItemRoot(it)) cells.add(it) }
                                            MenuGlass.apply(content, cells, glass.getBoolean("round", false)) {
                                                menuGlass() && glass.getBoolean("wallpaper", true)
                                            }
                                        }
                                    } else if (homeGlass()) {
                                        HomeMenuGlass.apply(content, glass.getBoolean("round", false)) {
                                            homeGlass() && glass.getBoolean("wallpaper", true)
                                        }
                                    }
                                }.onFailure { logger("应用菜单布局失败", it) }
                            }, 60L)
                        }
                    })
                    count++
                }
            }
        }.onFailure { logger("PopupWindow Hook 安装失败", it) }
        installed = count > 0
        return installed
    }

    /** 只认聊天长按菜单：至少命中 2 个聊天专属文案，避免误伤其它弹窗。 */
    private fun isChatMenu(root: View): Boolean {
        var matches = 0
        walk(root) { view ->
            if (view is TextView) {
                val text = view.text?.toString()?.trim().orEmpty()
                if (text in CORE_MENU_LABELS) matches++
            }
        }
        return matches >= 2
    }

    private fun applyLayout(popup: PopupWindow, root: View) {
        val itemRoots = ArrayList<View>()
        walk(root) { view -> if (isItemRoot(view)) itemRoots.add(view) }
        if (itemRoots.size < 2) {
            return
        }
        val detectedItems = itemRoots.mapNotNull { it.parent as? View }.distinct()
        val rowViews = detectedItems.mapNotNull { it.parent as? ViewGroup }.distinct()
        if (detectedItems.isEmpty() || rowViews.isEmpty()) return
        val container = rowViews.first().parent as? ViewGroup ?: return
        if (rowViews.any { it.parent !== container }) {
            HLog.e("[Hchat:ChatMenuLayout] abort: rows not in same container")
            return
        }

        // 以行容器的直接子项为准，保证未识别的新菜单项也不丢失。
        val items = ArrayList<View>()
        for (row in rowViews) {
            val children = row.children().filter { it !== row }
            if (children.isEmpty()) {
                HLog.e("[Hchat:ChatMenuLayout] abort: empty row")
                return
            }
            items.addAll(children)
        }
        if (items.size < 2) {
            HLog.e("[Hchat:ChatMenuLayout] abort: items=" + items.size)
            return
        }
        val labels = items.mapNotNull { itemText(it)?.filterNot(Char::isWhitespace) }
        val needsPreview = items.size >= 10 && labels.none { it.contains("预览语音") } &&
            labels.any { it == "听筒播放" || it == "扬声器播放" || it == "转文字" || it == "转文字(普通话)" }
        val preview = if (needsPreview) com.aeonlab.toolkit.hooks.items.voicepreview.VoicePreviewOverflow.take(root) else null
        if (preview != null) {
            val sample = items.first()
            items.add(TextView(root.context).apply {
                text = "▶\n预览语音[A]"
                gravity = android.view.Gravity.CENTER
                setTextColor(Color.WHITE)
                textSize = 10f
                minimumHeight = sample.height
                setOnClickListener { popup.dismiss(); android.os.Handler(android.os.Looper.getMainLooper()).post { preview() } }
            })
        }
        val signature = items.mapNotNull { itemText(it) }.joinToString("|")
        synchronized(appliedSignatures) {
            if (appliedSignatures[root] == signature) return
        }

        val columns = ChatMenuLayoutSettings.columns(prefs)
        val rows = ChatMenuLayoutSettings.rows(prefs)
        val scale = ChatMenuLayoutSettings.scale(prefs)
        val density = root.resources.displayMetrics.density
        val itemHeight = items.first().height.takeIf { it > 0 } ?: (96 * density).toInt()
        val dividerSource = container.children().firstOrNull { it !is LinearLayout } as? View
        val dividerHeight = dividerSource?.height?.takeIf { it > 0 } ?: 1

        for (item in items) (item.parent as? ViewGroup)?.removeView(item)

        val columnCount = columns.coerceAtLeast(1)
        val finalRows = LinearLayout(root.context).apply {
            orientation = LinearLayout.VERTICAL
        }
        var index = 0
        var rowIndex = 0
        while (index < items.size) {
            if (rowIndex > 0) finalRows.addView(makeDivider(root, dividerSource, dividerHeight))
            val rowView = LinearLayout(root.context).apply {
                orientation = LinearLayout.HORIZONTAL
                if (columnCount > 5) weightSum = columnCount.toFloat()
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            }
            for (column in 0 until columnCount) {
                if (index >= items.size) break
                val cell = items[index++]
                if (columnCount > 5) {
                    val cap = (2 * density * 5 / columnCount).toInt()
                    cell.minimumWidth = 0
                    cell.setPaddingRelative(minOf(cell.paddingStart, cap), cell.paddingTop,
                        minOf(cell.paddingEnd, cap), cell.paddingBottom)
                }
                rowView.addView(
                    cell,
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                )
            }
            finalRows.addView(rowView)
            rowIndex++
        }
        if (finalRows.childCount == 0) {
            HLog.e("[Hchat:ChatMenuLayout] abort: rebuild empty")
            return
        }
        container.removeAllViews()

        val totalRows = (items.size + columnCount - 1) / columnCount
        val visibleRows = rows.coerceAtLeast(1)
        if (totalRows > visibleRows) {
            val maxHeight = (visibleRows * itemHeight + (visibleRows - 1) * dividerHeight + 4 * density).toInt()
            container.addView(
                ScrollView(root.context).apply {
                    isVerticalScrollBarEnabled = false
                    overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
                    addView(
                        finalRows,
                        ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        )
                    )
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxHeight)
                }
            )
        } else {
            container.addView(
                finalRows,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }

        val factor = scale / 100f
        root.pivotX = root.width / 2f
        root.pivotY = 0f
        root.scaleX = factor
        root.scaleY = factor
        popup.update()
        synchronized(appliedSignatures) { appliedSignatures[root] = signature }
    }

    private fun makeDivider(root: View, source: View?, height: Int): View {
        return View(root.context).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height)
            background = source?.background
            if (background == null) setBackgroundColor(Color.argb(40, 128, 128, 128))
        }
    }

    /** 结构识别菜单项：图标 + 非空单行短文案；不依赖白名单，避免微信新增项被丢弃。 */
    private fun isItemRoot(view: View): Boolean {
        if (view !is LinearLayout || view.childCount < 2) return false
        var hasIcon = false
        var hasText = false
        for (index in 0 until view.childCount) {
            val child = view.getChildAt(index)
            if (child is android.widget.ImageView) hasIcon = true
            if (child is TextView && child.text?.toString()?.trim().orEmpty().isNotEmpty()) hasText = true
        }
        return hasIcon && hasText
    }

    private fun itemText(item: View): String? {
        var text: String? = null
        walk(item) { view ->
            if (text == null && view is TextView) {
                val value = view.text?.toString()?.trim().orEmpty()
                if (value.isNotEmpty()) text = value
            }
        }
        return text
    }

    private fun walk(view: View, visitor: (View) -> Unit) {
        visitor(view)
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) walk(view.getChildAt(index), visitor)
        }
    }

    private fun ViewGroup.children(): List<View> = (0 until childCount).map { getChildAt(it) }

    companion object {
        /** 聊天菜单专属文案，用来识别弹窗类型，不做菜单项白名单。 */
        private val CORE_MENU_LABELS = setOf(
            "撤回", "引用", "多选", "提醒", "连续朗读", "搜一搜", "翻译",
            "转发[A]", "保存[A]", "转文字", "听筒播放", "背景播放", "预览语音[A]"
        )
    }
}
