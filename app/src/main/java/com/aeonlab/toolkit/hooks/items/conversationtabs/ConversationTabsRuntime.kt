package com.aeonlab.toolkit.hooks.items.conversationtabs

import android.content.SharedPreferences
import com.aeonlab.toolkit.hooks.items.messagebubble.GlassFeature
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.RelativeLayout
import android.widget.FrameLayout
import com.aeonlab.toolkit.xposed.compat.XC_MethodHook
import com.aeonlab.toolkit.hooks.core.DexInstallScheduler
import com.aeonlab.toolkit.hooks.core.FeatureContext
import com.aeonlab.toolkit.hooks.core.HookRegistry
import com.aeonlab.toolkit.hooks.items.conversationgroup.ConversationGroupHomeProjection
import com.aeonlab.toolkit.preferences.AeonLabStorage
import com.aeonlab.toolkit.utils.HLog
import com.aeonlab.toolkit.utils.KavaReflector
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/** A page-local overlay below the native title; no row hooks or scroll-time tree scans. */
internal object ConversationTabsRuntime {
    private const val TAG = "[AeonLab:ConversationTabs]"
    private const val ROOT_TAG = "aeonlab:conversation-tabs-root"
    internal const val WALLPAPER_Y_TAG = 0x48435402
    private const val HOST_TAG_ID = 0x48435401
    private const val MAIN_VIEW_CLASS = "com.tencent.mm.ui.conversation.MainUIView"
    private const val CONTENT_ID_NAME = "jlt"
    private const val ACTION_BAR_ID_NAME = "ei"
    private val main = Handler(Looper.getMainLooper())
    private val worker = ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS,
        ArrayBlockingQueue<Runnable>(1),
        { task -> Thread(task, "AeonLab-ConversationTabs").apply { isDaemon = true } },
        ThreadPoolExecutor.DiscardOldestPolicy())
    private val reloadLock = Any()
    private val revision = AtomicLong()
    private val lifecycle = AtomicLong()
    private var pendingDelivery: Runnable? = null
    // Host 由标签栏自身持有；全局索引不能经 View/Activity 反向保活 MainUI。
    private val hosts = WeakHashMap<Any, WeakReference<Host>>()
    private val bitmaps = object : LruCache<String, Bitmap>(2 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    fun clearBitmapCache() {
        synchronized(reloadLock) {
            bitmaps.evictAll()
        }
    }
    @Volatile private var context: FeatureContext? = null
    private var hookedMainUi: Class<*>? = null
    private var listener: SharedPreferences.OnSharedPreferenceChangeListener? = null
    private var account = ""
    private var selectedId = "all"
    private var config = ConversationTabsConfig()
    private var loadedIcons: Map<String, Bitmap> = emptyMap()
    private var compiledFilters: Map<String, ConversationTabFilter> = emptyMap()
    @Volatile private var filter: ConversationTabFilter? = null
    @Volatile private var ready = false
    private val refresh = Runnable { ConversationGroupHomeProjection.refresh() }

    private data class Host(
        val root: ViewGroup,
        val fixedParent: FrameLayout,
        val strip: HorizontalScrollView,
        val content: LinearLayout,
        var list: View? = null,
        var baseTopMargin: Int? = null,
        var appliedTopMargin: Int? = null,
        var baseBottomMargin: Int? = null,
        var appliedBottomMargin: Int? = null,
        val actionBarId: Int,
        val moreButtonId: Int = 0,
        var moreButton: View? = null,
        var actionBar: View? = null,
        var pinnedBottom: Int? = null,
        var settleUntil: Long = 0L,
        var officialLift: Int = 0,
        var headerExitUntil: Long = 0L,
        val headerClips: MutableMap<View, Pair<Rect?, Rect>> = WeakHashMap(),
        val shiftedRows: MutableMap<View, RowShift> = WeakHashMap(),
        var emptySpacer: WeakReference<View>? = null,
        var nativeSpacer: WeakReference<View>? = null,
        var tabGlass: TabGlassSurface? = null,
        var rowGlass: HomeRowBinding? = null,
        var emptyBase: Int = 0,
        var emptyApplied: Int = 0,
        var tailBase: Int = 0,
        var tailApplied: Int? = null,
        var tailCount: Int = 0,
        var tailHeight: Int = 0,
        var traceGeometry: Boolean = false,
        var alignAttempts: Int = 0,
        var alignPending: Boolean = false,
        var barAppliedY: Float? = null,
        var barBaseY: Float = 0f,
        var pinnedWidth: Int = 0,
        var pinnedHeight: Int = 0,
        var pinnedBarHeight: Int = 0,
        val titleLocation: IntArray = IntArray(2),
        val parentLocation: IntArray = IntArray(2),
        val countHeaderId: Int,
        val headerTitleId: Int,
        var panelStateMethod: java.lang.reflect.Method? = null,
        var panelStateFailed: Boolean = false,
        var baseClip: Rect? = null,
        var appliedClip: Rect? = null,
        var baseTranslationY: Float = 0f,
        var appliedTranslationY: Float? = null,
        val listLocation: IntArray = IntArray(2),
        var headerTitle: TextView? = null,
        var headerTitleVisibility: Int? = null,
        var enabled: Boolean = false,
        var dirty: Boolean = true,
        var observer: ViewTreeObserver? = null,
        var layoutListener: ViewTreeObserver.OnGlobalLayoutListener? = null,
        var drawListener: ViewTreeObserver.OnPreDrawListener? = null,
        var attachListener: View.OnAttachStateChangeListener? = null,
        val buttons: MutableList<Pair<String, LinearLayout>> = arrayListOf()
    )

    fun initialize(featureContext: FeatureContext) {
        if (context != null) return
        if (!installUiHooks(featureContext.hostClassLoader())) return
        synchronized(reloadLock) {
            lifecycle.incrementAndGet()
            context = featureContext
        }
        ConversationGroupHomeProjection.setTabFilter { filter }
        listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> reload() }.also {
            AeonLabStorage.preferences(featureContext.hostContext(), ConversationTabsStore.PREFS_NAME)
                .registerOnSharedPreferenceChangeListener(it)
        }
        // Hosts created before the DexKit-backed feature initialization are rendered here too.
        reload()
    }

    /** Register before LauncherUI is created; this path does not need DexKit or account state. */
    @Synchronized
    fun installUiHooks(classLoader: ClassLoader): Boolean {
        val clazz = KavaReflector.loadClass("com.tencent.mm.ui.conversation.MainUI", classLoader)
            ?: run {
                HLog.e("$TAG 未找到 com.tencent.mm.ui.conversation.MainUI，标签分组未安装")
                return false
            }
        if (hookedMainUi == clazz) return true
        val layout = KavaReflector.findMethodRecursive(clazz, "getLayoutView") ?: run {
            HLog.e("$TAG 未找到 MainUI.getLayoutView，标签分组未安装")
            return false
        }
        val resume = KavaReflector.findMethodRecursive(clazz, "onResume") ?: return false
        val destroy = KavaReflector.findMethodRecursive(clazz, "onDestroy") ?: return false
        val rootField = KavaReflector.declaredFields(clazz).singleOrNull {
            !KavaReflector.isStatic(it) && it.type.name == MAIN_VIEW_CLASS
        } ?: run {
            HLog.e("$TAG 未找到 MainUI 的唯一 MainUIView 字段，标签分组未安装")
            return false
        }
        val hooks = arrayListOf<XC_MethodHook.Unhook>()
        return runCatching {
            hooks += HookRegistry.get().hook(layout, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (param.hasThrowable() || !clazz.isInstance(param.thisObject)) return
                    val original = param.result as? View ?: return
                    clearChangedAccount()
                    ensureHost(param.thisObject!!, original)
                    reload()
                }
            })
            hooks += HookRegistry.get().hook(resume, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (param.hasThrowable() || !clazz.isInstance(param.thisObject)) return
                    clearChangedAccount()
                    // getLayoutView inflates a NEW root. Read the existing native root instead.
                    val root = KavaReflector.readField(rootField, param.thisObject) as? View
                    if (root != null) ensureHost(param.thisObject!!, root)
                    reload()
                }
            })
            hooks += HookRegistry.get().hook(destroy, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (!clazz.isInstance(param.thisObject)) return
                    hosts.remove(param.thisObject)?.get()?.let { removeHost(it) }
                    if (liveHosts().isEmpty()) synchronized(reloadLock) {
                        invalidateLoads()
                        filter = null; loadedIcons = emptyMap(); compiledFilters = emptyMap(); bitmaps.evictAll()
                    }
                }
            })
            hookedMainUi = clazz
            true
        }.getOrElse {
            hooks.forEach { hook -> HookRegistry.get().unhook(hook) }
            HLog.e("$TAG 安装 MainUI 生命周期失败", it)
            false
        }
    }

    private fun ensureHost(owner: Any, root: View) {
        runCatching {
            val previous = hosts[owner]?.get()
            if (previous != null && previous.root === root &&
                previous.strip.parent === previous.fixedParent && findFixedParent(root) === previous.fixedParent) {
                previous.dirty = true
                previous.rowGlass?.run()
                return
            }
            if (previous != null) {
                hosts.remove(owner)
                removeHost(previous)
            }
            val host = attach(root) ?: return
            hosts[owner] = WeakReference(host)
            render(host)
            runCatching { host.rowGlass = HomeRowBinding(host.root, ::findConversationList) }
                .onFailure { HLog.e("$TAG 会话行高光挂载失败", it) }
        }.onFailure { HLog.e("$TAG 挂载顶栏失败", it) }
    }

    private fun attach(original: View): Host? {
        val root = original as? ViewGroup ?: run {
            HLog.e("$TAG MainUI.getLayoutView 返回的不是 ViewGroup: ${original.javaClass.name}")
            return null
        }
        val fixedParent = findFixedParent(root) ?: run {
            // getLayoutView() runs before MMActivityController adds the page to its
            // content layer. Wait for onResume, when the native bounce hierarchy exists.
            return null
        }
        val actionBarId = root.resources.getIdentifier(ACTION_BAR_ID_NAME, "id", "com.tencent.mm")
        if (actionBarId == 0 || fixedParent.findViewWithTag<View>(ROOT_TAG) != null) return null
        val strip = HorizontalScrollView(original.context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            visibility = View.GONE
            tag = ROOT_TAG
            id = View.generateViewId()
        }
        val row = LinearLayout(original.context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        strip.addView(row, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val stripParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        fixedParent.addView(strip, stripParams)
        strip.bringToFront()
        val host = Host(root, fixedParent, strip, row, actionBarId = actionBarId,
            moreButtonId = root.resources.getIdentifier("jga", "id", "com.tencent.mm"),
            countHeaderId = root.resources.getIdentifier("wk", "id", "com.tencent.mm"),
            headerTitleId = root.resources.getIdentifier("text1", "id", "android"))
        strip.setTag(HOST_TAG_ID, host)
        host.attachListener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(view: View) { observeGeometry(host) }
            override fun onViewDetachedFromWindow(view: View) {
                stopObservingGeometry(host)
                restoreHeaderTitle(host)
                restoreListClip(host)
                restoreListTranslation(host)
                if (host.enabled) host.strip.visibility = View.INVISIBLE
            }
        }.also(root::addOnAttachStateChangeListener)
        return host
    }

    private fun liveHosts(): List<Host> {
        val current = arrayListOf<Host>()
        val entries = hosts.entries.iterator()
        while (entries.hasNext()) {
            val host = entries.next().value.get()
            if (host == null) entries.remove() else current.add(host)
        }
        return current
    }

    private fun removeHost(host: Host) {
        runCatching { host.rowGlass?.close() }.onFailure { HLog.e("$TAG 会话行高光解绑失败", it) }
        host.rowGlass = null
        host.strip.setTag(HOST_TAG_ID, null)
        setHostEnabled(host, false)
        host.attachListener?.let(host.root::removeOnAttachStateChangeListener)
        (host.strip.parent as? ViewGroup)?.removeView(host.strip)
        host.content.removeAllViews()
        host.buttons.clear()
    }

    /** The controller's page-local content frame, outside any optional bounce wrapper. */
    private fun findFixedParent(root: View): FrameLayout? {
        val id = root.resources.getIdentifier(CONTENT_ID_NAME, "id", "com.tencent.mm")
        if (id == 0) return null
        var parent = root.parent
        while (parent is ViewGroup) {
            if (parent.id == id) return parent as? FrameLayout
            parent = parent.parent
        }
        return null
    }

    private fun findConversationList(root: ViewGroup): View? {
        for (index in 0 until root.childCount) {
            val child = root.getChildAt(index)
            val name = child.javaClass.name
            if (name == "com.tencent.mm.ui.conversation.ConversationListView" ||
                name == "com.tencent.mm.ui.conversation.recycler.ConversationRecyclerView") {
                if (child.visibility != View.GONE) return child
            }
        }
        return null
    }

    private fun setHostEnabled(host: Host, enabled: Boolean) {
        host.enabled = enabled
        host.dirty = true
        if (enabled) {
            // INVISIBLE participates in measurement but cannot flash over the status bar.
            host.strip.visibility = View.INVISIBLE
            observeGeometry(host)
        } else {
            stopObservingGeometry(host)
            host.pinnedBottom = null
            restoreListGeometry(host)
            host.strip.visibility = View.GONE
        }
    }

    private fun observeGeometry(host: Host) {
        if (!host.enabled || !host.root.isAttachedToWindow) return
        val observer = host.root.viewTreeObserver
        if (host.observer === observer) return
        stopObservingGeometry(host)
        host.dirty = true
        host.observer = observer
        host.layoutListener = ViewTreeObserver.OnGlobalLayoutListener { host.dirty = true }
            .also(observer::addOnGlobalLayoutListener)
        host.drawListener = ViewTreeObserver.OnPreDrawListener {
            runCatching { updateGeometry(host) }.getOrElse {
                setHostEnabled(host, false)
                HLog.e("$TAG 更新标签栏坐标失败", it)
                true
            }
        }.also(observer::addOnPreDrawListener)
    }

    private fun stopObservingGeometry(host: Host) {
        restoreTail(host)
        releaseBar(host)
        host.observer?.takeIf { it.isAlive }?.let { observer ->
            host.layoutListener?.let(observer::removeOnGlobalLayoutListener)
            host.drawListener?.let(observer::removeOnPreDrawListener)
        }
        host.observer = null
        host.layoutListener = null
        host.drawListener = null
    }

    // 只处理首尾均可见、原生页头仍在顶部的短列表。按未补偿的起点量取，避免帧间累加。
    private class RowShift(val base: Float, var applied: Float)
    // 首行上移后原生下拉提示可能露在标签带下方。仅裁掉页头与会话重叠的部分，
    // 不改变测量、触摸、列表或壁纸坐标。面板打开、页头复用时归还原裁剪。
    private fun clipOfficialHeaders(host: Host, list: android.widget.ListView?, first: Int, end: Int, exitTop: Int? = null) {
        val active = list != null && first in 1 until end && (exitTop != null || host.officialLift > 0)
        val clips = host.headerClips
        if (clips.isNotEmpty()) {
            val iterator = clips.entries.iterator()
            while (iterator.hasNext()) {
                val (view, state) = iterator.next()
                if (active && list != null && view.parent === list && list.indexOfChild(view) in 0 until first) continue
                if (view.clipBounds == state.second) view.clipBounds = state.first
                iterator.remove()
            }
        }
        if (!active || list == null) return
        val target = exitTop ?: ((list.getChildAt(first) ?: return).top - host.officialLift)
        for (index in 0 until first) {
            val view = list.getChildAt(index) ?: continue
            val limit = kotlin.math.floor(target - view.top - view.translationY).toInt()
            val state = clips[view]
            if (state == null && (view.height <= 0 || limit >= view.height)) continue
            val current = view.clipBounds
            if (state != null && current != state.second) continue
            val base = if (state == null) current else state.first
            val top = base?.top ?: 0
            val bottom = base?.bottom ?: view.height
            if (limit >= bottom || view.height <= 0) {
                if (state != null) { view.clipBounds = base; clips.remove(view) }
                continue
            }
            val clipped = Rect(base?.left ?: 0, top, base?.right ?: view.width, maxOf(top, limit))
            if (current != clipped) {
                clips[view] = base to clipped
                view.clipBounds = clipped
            }
        }
    }
    // 切换先还原行；数据刷新前的旧页头不能早一帧露出来。
    private fun beginHeaderExit(host: Host, now: Long) {
        if (host.headerClips.isEmpty()) return
        host.headerExitUntil = now + 1600L
        shiftRows(host, null, 0, keepHeaders = true)
        host.root.postDelayed({
            if (host.headerExitUntil == now + 1600L) host.root.invalidate()
        }, 1600L)
    }
    private fun finishHeaderExit(host: Host, list: android.widget.ListView?, target: Int, now: Long) {
        if (host.headerExitUntil == 0L) return
        if (list != null && now < host.headerExitUntil && !list.isPressed && list.firstVisiblePosition == 0) {
            // 依实际页头边界动态释放，不等待固定延时；兼容刷新时替换页头。
            clipOfficialHeaders(host, list, list.headerViewsCount, list.childCount, target)
            if (host.headerClips.isNotEmpty()) return
        }
        host.headerExitUntil = 0L
        clipOfficialHeaders(host, null, 0, 0)
    }
    // 只平移会话行。页头、列表的窗口矩形、背景和原生滚动坐标不动。
    private fun shiftRows(host: Host, list: android.widget.ListView?, lift: Int, keepHeaders: Boolean = false) {
        val first = if (list == null || lift <= 0) 0 else list.headerViewsCount
        val end = if (list == null || lift <= 0 || list.firstVisiblePosition != 0) 0
            else minOf(list.childCount, list.count - list.footerViewsCount)
        val rows = host.shiftedRows
        if (rows.isNotEmpty()) {
            val it = rows.entries.iterator()
            while (it.hasNext()) {
                val (row, state) = it.next()
                if (list != null && row.parent === list && list.indexOfChild(row) in first until end) continue
                if (row.translationY == state.applied) row.translationY = state.base
                it.remove()
            }
        }
        host.officialLift = if (first < end) lift else 0
        if (!keepHeaders) {
            host.headerExitUntil = 0L
            clipOfficialHeaders(host, list, first, end)
        }
        if (list == null) return
        for (index in first until end) {
            val row = list.getChildAt(index) ?: continue
            val y = row.translationY
            val previous = rows[row]
            val state = if (previous != null && previous.applied == y) previous
                else RowShift(y, y).also { rows[row] = it }
            state.applied = state.base - lift
            if (state.applied != y) row.translationY = state.applied
        }
    }
    private fun officialGap(list: android.widget.ListView, target: Int, stripHeight: Int): Int {
        val first = list.headerViewsCount
        if (list.firstVisiblePosition != 0 || list.count <= first || list.childCount != list.count ||
            list.isPressed || stripHeight <= 0) return 0
        val row = list.getChildAt(first) ?: return 0
        val last = list.getChildAt(list.childCount - 1) ?: return 0
        val gap = row.top - target
        if (gap !in maxOf(1, stripHeight / 2)..(list.height / 2)) return 0
        // 末行超出可用高度时不能把可滚动的长列表当作短列表。
        if (last.top + last.height > list.height - list.paddingBottom + 2) return 0
        return gap
    }
    private fun releaseEmptySpacer(host: Host) {
        host.nativeSpacer = null
        val spacer = host.emptySpacer?.get()
        host.emptySpacer = null
        if (spacer == null) return
        val lp = spacer.layoutParams ?: return
        if (lp.height == host.emptyApplied) {
            lp.height = host.emptyBase
            spacer.layoutParams = lp
        }
    }

    // Only a single visible, inert footer in a confirmed empty filtered ListView.
    private fun fitEmptySpacer(host: Host, list: android.widget.ListView, clipTop: Int, eligible: Boolean) {
        if (list.isInLayout || list.isPressed) return
        val headers = list.headerViewsCount
        if (!eligible || headers < 1 || list.footerViewsCount != 1 ||
            list.count != headers + 1 || host.tailApplied != null || host.headerExitUntil != 0L) {
            releaseEmptySpacer(host)
            return
        }
        val index = headers - list.firstVisiblePosition
        if (index !in 0 until list.childCount) return
        val wrapper = list.getChildAt(index) as? ViewGroup ?: return
        if (wrapper.childCount != 1 || wrapper.isClickable || wrapper.hasOnClickListeners()) return
        val spacer = wrapper.getChildAt(0) ?: return
        if (spacer.javaClass != View::class.java || spacer.isClickable || spacer.hasOnClickListeners() ||
            spacer.background != null || spacer.contentDescription != null || spacer.visibility != View.VISIBLE) return
        val lp = spacer.layoutParams ?: return
        if (host.nativeSpacer?.get() === spacer) return
        if (host.emptySpacer?.get() !== spacer) releaseEmptySpacer(host)
        if (host.emptySpacer != null && lp.height != host.emptyApplied) {
            host.emptySpacer = null
            host.nativeSpacer = WeakReference(spacer)
            return
        }
        if (lp.height < 0) return
        val base = if (host.emptySpacer == null) lp.height else host.emptyBase
        val available = list.height - maxOf(clipTop, list.paddingTop) - list.paddingBottom
        if (available <= base) {
            releaseEmptySpacer(host)
            return
        }
        if (lp.height == available) return
        host.emptyBase = base
        host.emptyApplied = available
        host.emptySpacer = WeakReference(spacer)
        lp.height = available
        spacer.layoutParams = lp
    }

    private fun restoreTail(host: Host) {
        releaseEmptySpacer(host)
        val applied = host.tailApplied ?: return
        host.tailApplied = null
        val list = host.list as? android.widget.ListView ?: return
        if (list.paddingBottom == applied) list.setPadding(list.paddingLeft, list.paddingTop, list.paddingRight, host.tailBase)
    }
    // 只在公众号切入/切出后的刷新窗口检查原生列表头，不改变正常滚动位置。
    private fun alignFirstRow(host: Host, view: View, target: Int) {
        val list = view as? android.widget.ListView ?: return
        if (host.tailApplied != null && (list.count != host.tailCount || list.height != host.tailHeight ||
                list.paddingBottom != host.tailApplied)) restoreTail(host)
        if (host.alignPending || host.alignAttempts >= 3 || android.os.SystemClock.uptimeMillis() > host.settleUntil) return
        val first = list.headerViewsCount
        if (list.firstVisiblePosition > first || list.count <= first || list.isPressed) return
        val row = list.getChildAt(first - list.firstVisiblePosition) ?: return
        val initialTop = row.top
        val gap = initialTop - target
        if (gap < maxOf(1, host.strip.height / 2) || gap > list.height / 2) return
        host.alignPending = true
        val deadline = host.settleUntil
        list.postOnAnimation {
            host.alignPending = false
            if (host.settleUntil != deadline || android.os.SystemClock.uptimeMillis() > deadline ||
                !host.enabled || host.list !== list || !list.isShown || !host.strip.isShown || list.isPressed ||
                list.headerViewsCount != first || list.count <= first || list.firstVisiblePosition > first ||
                list.getChildAt(first - list.firstVisiblePosition) !== row) return@postOnAnimation
            if (row.top != initialTop || list.isInLayout) { host.settleUntil = 0L; return@postOnAnimation }
            // ListView 到达末项时可能将整组子项下推以填满底部。只在首尾同时可见时
            // 给短列表留出缺少的滚动距离，不插入会话、不修改适配器或原生 header。
            if (host.tailApplied == null && list.childCount > 0 && list.firstVisiblePosition + list.childCount == list.count) {
                val last = list.getChildAt(list.childCount - 1) ?: return@postOnAnimation
                val reserve = list.height - list.paddingBottom - last.top - last.height + gap
                if (reserve in 1..(list.height - list.paddingBottom - target - row.height).coerceAtLeast(0)) {
                    host.tailBase = list.paddingBottom
                    host.tailCount = list.count
                    host.tailHeight = list.height
                    host.tailApplied = list.paddingBottom + reserve
                    list.setPadding(list.paddingLeft, list.paddingTop, list.paddingRight, list.paddingBottom + reserve)
                }
            }
            HLog.e("$TAG tabAlign gap=$gap target=$target tail=${host.tailApplied} attempt=${host.alignAttempts}")
            host.alignAttempts++
            list.setSelectionFromTop(first, target - list.paddingTop)
        }
    }
    // 8.0.49 短列表落定后标题栏仍显示，但原生更多按钮的 clickable 被清除。
    // 仅恢复仍有原生监听器的按钮，不安装替代菜单或代理触摸。
    private fun repairOfficialMore(bar: View, button: View?, lift: Int, pressed: Boolean) {
        if (lift <= 0 || pressed || button == null || button.isClickable || !button.isEnabled ||
            !button.isShown || button.rootView !== bar.rootView ||
            button.contentDescription?.toString() != "更多功能按钮" || !button.hasOnClickListeners()) return
        var parent = button.parent
        while (parent is View && parent !== bar) parent = parent.parent
        if (parent === bar) button.isClickable = true
    }
    private fun releaseBar(host: Host) {
        val bar = host.actionBar
        if (bar != null && host.barAppliedY == bar.translationY) bar.translationY = host.barBaseY
        host.barAppliedY = null
    }
    private fun updateGeometry(host: Host): Boolean {
        if (!host.enabled || host.strip.parent !== host.fixedParent) return true
        if (host.dirty) {
            host.dirty = false
            val list = findConversationList(host.root)
            if (host.list !== list) {
                restoreListGeometry(host)
                host.list = list
                host.baseTopMargin = null
                host.appliedTopMargin = null
                host.baseBottomMargin = null
                host.appliedBottomMargin = null
                host.baseClip = list?.clipBounds?.let { Rect(it) }
                host.baseTranslationY = list?.translationY ?: 0f
                host.appliedTranslationY = null
                host.panelStateMethod = if (list?.javaClass?.name == "com.tencent.mm.ui.conversation.ConversationListView")
                    KavaReflector.findMethodRecursive(list.javaClass, "k")?.takeIf {
                        it.parameterTypes.isEmpty() && it.returnType == Boolean::class.javaPrimitiveType
                    }?.apply { isAccessible = true } else null
                host.panelStateFailed = false
            }
            if (host.actionBar?.isAttachedToWindow != true ||
                host.actionBar?.rootView !== host.root.rootView) {
                releaseBar(host)
                host.moreButton = null
                host.actionBar = host.root.rootView.findViewById(host.actionBarId)
            }
            if (host.moreButtonId != 0 && host.moreButton?.isAttachedToWindow != true) {
                host.moreButton = host.actionBar?.findViewById<View>(host.moreButtonId)
            }
            // 真机视图树里重复标题位于列表页头 wk 下的 cg7；列表内另有多个无关 cg7。
            val nextTitle = if (host.countHeaderId != 0 && host.headerTitleId != 0)
                host.list?.findViewById<View>(host.countHeaderId)?.findViewById<TextView>(host.headerTitleId)
                else null
            if (host.headerTitle !== nextTitle) {
                restoreHeaderTitle(host)
                host.headerTitle = nextTitle
            }
        }
        val actionBar = host.actionBar
        val list = host.list ?: run { releaseBar(host); return true }
        // 当前 APK 的 onLayout 使用 k() 输出 isHeaderOpen；节点 isShown 不代表面板已展开。
        val miniPanelOpen = try {
            if (host.panelStateFailed) true else host.panelStateMethod?.invoke(list) == true
        } catch (error: Throwable) {
            if (!host.panelStateFailed) HLog.e("$TAG 读取原生小程序展开状态失败: ${list.javaClass.name}#k()Z", error)
            host.panelStateFailed = true
            true
        }
        if (host.traceGeometry && android.os.SystemClock.uptimeMillis() >= host.settleUntil - 1250L) {
            host.traceGeometry = false
            val lv = list as? android.widget.ListView
            HLog.e("$TAG tabGeometry type=${list.javaClass.simpleName} panel=$miniPanelOpen h=${list.height} first=${lv?.firstVisiblePosition} headers=${lv?.headerViewsCount} tail=${host.tailApplied} bar=${actionBar?.translationY}")
        }
        val stripHeight = host.strip.measuredHeight
        val listParams = list.layoutParams as? RelativeLayout.LayoutParams ?: run {
            host.strip.visibility = View.INVISIBLE
            restoreHeaderTitle(host)
            restoreListClip(host)
            return true
        }
        val current = listParams.topMargin
        if (host.appliedTopMargin != current) host.baseTopMargin = current
        val base = host.baseTopMargin ?: current
        val visibleScene = !miniPanelOpen && host.root.isShown && actionBar?.isShown == true &&
            actionBar.height > 0 && host.fixedParent.height > 0 && stripHeight > 0
        // taskbar onScroll 在 isInLayout 时会 a(0) 收起面板；开合期间保持布局不变。
        // 占位只随标签测量高度改变，展开后用属性位移抵消，不能在 k() 切换时 requestLayout。
        val desired = base + stripHeight
        // 固定负下边距补回上移后损失的覆盖高度；开合过程不改变布局。
        val currentBottom = listParams.bottomMargin
        if (host.appliedBottomMargin != currentBottom) host.baseBottomMargin = currentBottom
        val desiredBottom = (host.baseBottomMargin ?: currentBottom) - stripHeight
        if (host.appliedTranslationY != list.translationY) host.baseTranslationY = list.translationY
        val officialList = if (visibleScene && list is android.widget.ListView &&
            config.tabs.any { it.id == selectedId && it.kind == ConversationTabKind.OFFICIAL }) list else null
        if (miniPanelOpen) finishHeaderExit(host, null, 0, 0L)
        if (officialList == null && host.officialLift != 0) shiftRows(host, null, 0)
        val translation = host.baseTranslationY - if (miniPanelOpen) stripHeight.toFloat() else 0f
        if (list.translationY != translation) list.translationY = translation
        host.appliedTranslationY = translation
        syncBackdrop(list, if (miniPanelOpen) -stripHeight else 0)
        if (desired != current || desiredBottom != currentBottom) {
            listParams.bottomMargin = desiredBottom
            host.appliedBottomMargin = desiredBottom
            listParams.topMargin = desired
            host.appliedTopMargin = desired
            list.layoutParams = listParams
            host.strip.visibility = View.INVISIBLE
            restoreHeaderTitle(host)
            restoreListClip(host)
            // Let the native list lay out its header before displaying the added strip.
            return false
        }
        host.appliedTopMargin = current
        host.appliedBottomMargin = currentBottom
        if (!visibleScene) {
            finishHeaderExit(host, null, 0, 0L)
            releaseBar(host)
            host.strip.visibility = View.INVISIBLE
            restoreHeaderTitle(host)
            restoreListClip(host)
            return true
        }
        actionBar.getLocationInWindow(host.titleLocation)
        host.fixedParent.getLocationInWindow(host.parentLocation)
        // 短列表切换后父容器可能发生位移。保留点击前标题底边的窗口坐标，
        // 仍按当前父容器坐标换算；旋转、窗口尺寸或标题高度改变时解除固定。
        if (host.pinnedWidth != host.root.rootView.width || host.pinnedHeight != host.root.rootView.height ||
            host.pinnedBarHeight != actionBar.height) host.pinnedBottom = null
        // 窗口坐标已包含上帧补偿；先扣除本模块偏移，再对原生底边做一次校正。
        val y = actionBar.translationY
        if (host.barAppliedY != y) host.barBaseY = y
        val bottom = host.titleLocation[1] + actionBar.height
        val nativeBottom = bottom - (y - host.barBaseY).toInt()
        if (nativeBottom <= (host.pinnedBottom ?: Int.MIN_VALUE) &&
            android.os.SystemClock.uptimeMillis() > host.settleUntil &&
            config.tabs.none { it.id == selectedId && it.kind == ConversationTabKind.OFFICIAL }) host.pinnedBottom = null
        val targetBottom = minOf(nativeBottom, host.pinnedBottom ?: nativeBottom)
        val corrected = host.barBaseY + (targetBottom - nativeBottom)
        if (corrected != y) actionBar.translationY = corrected
        host.barAppliedY = if (targetBottom == nativeBottom) null else corrected
        val visibleTop = targetBottom - host.parentLocation[1]
        val top = visibleTop + host.fixedParent.scrollY
        // Property translation follows the native pull-down without requesting another layout.
        if (host.strip.y != top.toFloat()) host.strip.y = top.toFloat()
        val stripVisible = visibleTop >= 0 && visibleTop + stripHeight <= host.fixedParent.height
        host.strip.visibility = if (stripVisible) View.VISIBLE else View.INVISIBLE
        if (!stripVisible) {
            restoreHeaderTitle(host)
            restoreListClip(host)
            return true
        }
        // 标签启用时不再显示列表页头的第二份标题，不依赖其是否刚好与标签带相交。
        host.headerTitle?.let { title ->
            if (title.visibility == View.VISIBLE) {
                host.headerTitleVisibility = title.visibility
                title.visibility = View.INVISIBLE
            }
        }
        // 仅会话场景裁剪滚动绘制；展开面板前已撤销占位与裁剪，不裁掉“最近 / 搜索”。
        list.getLocationInWindow(host.listLocation)
        val rawTop = host.parentLocation[1] + visibleTop + stripHeight - host.listLocation[1]
        if (officialList != null) {
            val lift = if (officialList.isPressed) host.officialLift else officialGap(officialList, rawTop, stripHeight)
            if (lift != host.officialLift) {
                if (host.traceGeometry) HLog.e("$TAG officialLift=$lift target=$rawTop")
            }
            shiftRows(host, officialList, lift)
            repairOfficialMore(actionBar, host.moreButton, host.officialLift, officialList.isPressed)
        }
        val clipTop = rawTop.coerceIn(0, list.height)
        if (officialList == null) {
            if (host.headerExitUntil != 0L) finishHeaderExit(host, list as? android.widget.ListView, clipTop, android.os.SystemClock.uptimeMillis())
            alignFirstRow(host, list, clipTop)
        }
        if (list is android.widget.ListView) {
            val eligible = filter != null && officialList == null &&
                config.tabs.any { it.id == selectedId && it.kind != ConversationTabKind.ALL }
            fitEmptySpacer(host, list, clipTop, eligible)
        }
        val original = host.baseClip
        val clip = Rect(original?.left ?: 0, maxOf(original?.top ?: 0, clipTop),
            original?.right ?: list.width, original?.bottom ?: list.height)
        if (list.clipBounds != clip) list.clipBounds = clip
        host.appliedClip = clip
        return true
    }

    private fun restoreHeaderTitle(host: Host) {
        val original = host.headerTitleVisibility ?: return
        // 仅撤销自己写入的 INVISIBLE，保留宿主随后写入的 GONE 等状态。
        host.headerTitle?.let { if (it.visibility == View.INVISIBLE) it.visibility = original }
        host.headerTitleVisibility = null
    }

    private fun restoreListClip(host: Host) {
        val list = host.list ?: return
        if (host.appliedClip != null && list.clipBounds == host.appliedClip) {
            list.clipBounds = host.baseClip?.let { Rect(it) }
        }
        host.appliedClip = null
    }

    // 仅登记标签补偿量。宿主下拉、回弹等临时动画不能参与静态壁纸取样。
    private fun syncBackdrop(list: View, offset: Int) {
        val key = WALLPAPER_Y_TAG
        if ((list.getTag(key) as? Int ?: 0) == offset) return
        list.setTag(key, offset.takeIf { it != 0 })
        list.invalidate()
        val group = list as? android.widget.ListView ?: return
        // 只刷新列表页头和桌面容器，普通会话行不遍历。开合动画结束后再刷新一次。
        fun refreshHeaders() {
            var remaining = 360
            fun redraw(v: View, depth: Int) {
                if (--remaining < 0 || depth > 12 || v.visibility == View.GONE) return
                if (v.background != null || depth == 0) v.invalidate()
                if (v is ViewGroup) for (i in 0 until v.childCount) {
                    if (remaining <= 0) break
                    redraw(v.getChildAt(i), depth + 1)
                }
            }
            val n = (group.headerViewsCount - group.firstVisiblePosition).coerceIn(0, group.childCount)
            for (i in 0 until n) redraw(group.getChildAt(i), 0)
        }
        refreshHeaders()
        if (list.isAttachedToWindow) list.postDelayed({
            if (list.isAttachedToWindow && (list.getTag(key) as? Int ?: 0) == offset) {
                list.invalidate()
                refreshHeaders()
            }
        }, 480L)
    }
    private fun restoreListTranslation(host: Host) {
        shiftRows(host, null, 0)
        val list = host.list ?: return
        syncBackdrop(list, 0)
        if (list.translationY == host.appliedTranslationY) list.translationY = host.baseTranslationY
        host.appliedTranslationY = null
    }

    private fun restoreListGeometry(host: Host) {
        restoreTail(host)
        restoreListClip(host)
        restoreListTranslation(host)
        restoreHeaderTitle(host)
        host.headerTitle = null
        val list = host.list ?: return
        val params = list.layoutParams as? RelativeLayout.LayoutParams ?: return
        val base = host.baseTopMargin ?: return
        val baseBottom = host.baseBottomMargin ?: params.bottomMargin
        val restoreBottom = params.bottomMargin == host.appliedBottomMargin && params.bottomMargin != baseBottom
        if (restoreBottom) params.bottomMargin = baseBottom
        // Do not overwrite a native margin update that has not yet reached our next layout.
        if (params.topMargin == host.appliedTopMargin && params.topMargin != base) {
            params.topMargin = base
            list.layoutParams = params
        } else if (restoreBottom) {
            list.layoutParams = params
        }
        host.baseBottomMargin = null
        host.appliedBottomMargin = null
        host.baseTopMargin = null
        host.appliedTopMargin = null
    }

    // 调用方持有 reloadLock；后台队列和主线程待交付结果都只保留最新一份。
    private fun invalidateLoads() {
        revision.incrementAndGet()
        worker.queue.clear()
        pendingDelivery?.let(main::removeCallbacks)
        pendingDelivery = null
    }

    private fun reload() = synchronized(reloadLock) {
        val owner = context ?: return@synchronized
        invalidateLoads()
        val ticket = revision.get()
        val generation = lifecycle.get()
        worker.execute {
            if (ticket != revision.get()) return@execute
            runCatching {
                val nextAccount = ConversationTabsStore.accountKey()
                val next = ConversationTabsStore.load(owner.hostContext())
                if (ticket != revision.get()) return@runCatching
                val filters = if (next.enabled) next.tabs.associate { it.id to ConversationTabFilter(it) } else emptyMap()
                val images = if (!next.enabled) emptyMap() else buildMap {
                    for (tab in next.tabs) {
                        if (ticket != revision.get()) return@runCatching
                        if (tab.display == ConversationTabDisplay.NAME || tab.iconPath.isBlank()) continue
                        val bitmap = bitmaps.get(tab.iconPath) ?: ConversationTabsIconStore.loadBitmap(tab.iconPath)
                        if (bitmap != null) {
                            synchronized(reloadLock) {
                                if (ticket != revision.get()) return@runCatching
                                bitmaps.put(tab.iconPath, bitmap)
                            }
                            put(tab.iconPath, bitmap)
                        }
                    }
                }
                synchronized(reloadLock) {
                    if (ticket != revision.get() || context !== owner) return@synchronized
                    val delivery = Runnable {
                        synchronized(reloadLock) {
                            if (ticket != revision.get() || context !== owner) return@synchronized
                            pendingDelivery = null
                            if (account != nextAccount) { selectedId = "all"; account = nextAccount }
                            val changed = config != next
                            config = next
                            loadedIcons = images
                            compiledFilters = filters
                            if (config.tabs.none { it.id == selectedId }) selectedId = config.tabs.first { it.kind == ConversationTabKind.ALL }.id
                            if (config.enabled && !ready) {
                                DexInstallScheduler.schedule(ConversationTabsFeature.ID, "标签分组", DexInstallScheduler.Stage.BRIDGE) {
                                    if (context !== owner || lifecycle.get() != generation) return@schedule false
                                    val success = ConversationGroupHomeProjection.installTabs(owner)
                                    if (success) main.post {
                                        synchronized(reloadLock) {
                                            if (context === owner && lifecycle.get() == generation) {
                                                ready = true
                                                publish(); liveHosts().forEach(::render); requestRefresh()
                                            }
                                        }
                                    }
                                    success
                                }
                            }
                            publish()
                            liveHosts().forEach(::render)
                            if (changed) requestRefresh()
                            if (!config.enabled) bitmaps.evictAll()
                        }
                    }
                    pendingDelivery?.let(main::removeCallbacks)
                    pendingDelivery = delivery
                    main.post(delivery)
                }
            }.onFailure { HLog.e("$TAG 读取标签配置失败", it) }
        }
    }

    private fun publish() {
        filter = if (!ready || !config.enabled || account.isBlank() || liveHosts().isEmpty()) null else
            compiledFilters[selectedId]
    }

    private fun clearChangedAccount() {
        if (account == ConversationTabsStore.accountKey()) return
        filter = null
        selectedId = "all"
        config = ConversationTabsConfig()
        compiledFilters = emptyMap()
        loadedIcons = emptyMap()
        liveHosts().forEach {
            setHostEnabled(it, false)
            it.content.removeAllViews()
            it.buttons.clear()
        }
    }

    private fun select(id: String) {
        if (id == selectedId || config.tabs.none { it.id == id }) return
        val official = config.tabs.any { it.id == id && it.kind == ConversationTabKind.OFFICIAL }
        val leaving = config.tabs.any { it.id == selectedId && it.kind == ConversationTabKind.OFFICIAL }
        liveHosts().forEach { host ->
            if (leaving && !official && host.officialLift != 0) beginHeaderExit(host, android.os.SystemClock.uptimeMillis())
            else if (host.headerExitUntil != 0L) finishHeaderExit(host, null, 0, 0L)
            if (host.officialLift != 0) restoreListTranslation(host)
            restoreTail(host)
            if (official || leaving || host.pinnedBottom != null) {
                host.traceGeometry = true
                host.settleUntil = android.os.SystemClock.uptimeMillis() + 1600L
                host.alignAttempts = 0
            }
            // 退出公众号不能直接丢掉旧基准，否则原生下移会在下一帧重新暴露。
            if (official && host.pinnedBottom == null) host.actionBar?.takeIf { it.isShown && it.height > 0 }?.let { bar ->
                bar.getLocationInWindow(host.titleLocation)
                host.pinnedBottom = host.titleLocation[1] + bar.height
                host.pinnedWidth = host.root.rootView.width
                host.pinnedHeight = host.root.rootView.height
                host.pinnedBarHeight = bar.height
            }
            host.dirty = true
        }
        selectedId = id
        publish()
        liveHosts().forEach(::highlight)
        requestRefresh()
    }

    private fun requestRefresh() {
        main.removeCallbacks(refresh)
        main.postDelayed(refresh, 80L)
    }

    private fun render(host: Host) {
        setHostEnabled(host, config.enabled && account.isNotBlank())
        host.content.removeAllViews()
        host.buttons.clear()
        if (!host.enabled) return
        val ctx = host.root.context
        val density = ctx.resources.displayMetrics.density
        fun dp(value: Int) = (value * density + .5f).toInt()
        val surface = host.tabGlass ?: TabGlassSurface(
            host.strip, AeonLabStorage.preferences(ctx, GlassFeature.PREFS)
        ).also { host.tabGlass = it }
        surface.refresh()
        config.tabs.forEach { tab ->
            val button = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                minimumWidth = dp(48); minimumHeight = dp(48)
                setPadding(dp(14), dp(8), dp(14), dp(8))
                contentDescription = tab.name
                isFocusable = true
                setOnClickListener { select(tab.id) }
            }
            if (tab.display != ConversationTabDisplay.NAME) {
                val bitmap = loadedIcons[tab.iconPath]
                if (bitmap != null) {
                    button.addView(ImageView(ctx).apply {
                        setImageBitmap(bitmap); scaleType = ImageView.ScaleType.FIT_CENTER
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    }, LinearLayout.LayoutParams(dp(22), dp(22)))
                } else {
                    button.addView(TextView(ctx).apply { text = tab.icon; textSize = 18f
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO })
                }
            }
            if (tab.display != ConversationTabDisplay.ICON) {
                button.addView(TextView(ctx).apply {
                    text = tab.name; textSize = 14f; setSingleLine()
                    if (tab.display == ConversationTabDisplay.BOTH) setPadding(dp(6), 0, 0, 0)
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                })
            }
            host.content.addView(button, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            host.buttons.add(tab.id to button)
        }
        highlight(host)
    }

    private fun highlight(host: Host) {
        val dark = host.root.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val density = host.root.resources.displayMetrics.density
        host.buttons.forEach { (id, button) ->
            val selected = id == selectedId
            button.isSelected = selected
            button.background = if (selected) GradientDrawable().apply {
                cornerRadius = 8 * density; setColor(if (dark) 0x3325BA73 else 0x1825BA73)
            } else null
            for (i in 0 until button.childCount) (button.getChildAt(i) as? TextView)?.let {
                it.setTextColor(if (selected) 0xFF07A45E.toInt() else if (dark) Color.LTGRAY else Color.DKGRAY)
                it.setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
            }
        }
    }

    fun destroy(owner: FeatureContext) {
        val generation = synchronized(reloadLock) {
            if (context !== owner) return
            ConversationTabsIconPicker.cancelAll()
            invalidateLoads()
            listener?.let { AeonLabStorage.preferences(owner.hostContext(), ConversationTabsStore.PREFS_NAME)
                .unregisterOnSharedPreferenceChangeListener(it) }
            listener = null; context = null; filter = null; ready = false; account = ""
            loadedIcons = emptyMap(); compiledFilters = emptyMap(); bitmaps.evictAll()
            hookedMainUi = null
            lifecycle.incrementAndGet()
        }
        main.post {
            synchronized(reloadLock) {
                if (lifecycle.get() != generation || context != null) return@synchronized
                main.removeCallbacks(refresh)
                liveHosts().forEach(::removeHost)
                hosts.clear()
                ConversationGroupHomeProjection.refresh()
            }
        }
    }
}
