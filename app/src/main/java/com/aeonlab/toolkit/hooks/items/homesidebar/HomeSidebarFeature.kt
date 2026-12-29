package com.aeonlab.toolkit.hooks.items.homesidebar

import android.app.Activity
import android.app.Dialog
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import com.aeonlab.toolkit.hooks.api.core.WeChatApis
import com.aeonlab.toolkit.hooks.core.BaseFeature
import com.aeonlab.toolkit.hooks.core.FeatureContext
import com.aeonlab.toolkit.hooks.core.HookRegistry
import com.aeonlab.toolkit.preferences.AeonLabStorage
import com.aeonlab.toolkit.ui.FeatureSettingsProvider
import com.aeonlab.toolkit.ui.SettingsUI
import com.aeonlab.toolkit.ui.SimpleFeatureSettingsProvider
import com.aeonlab.toolkit.utils.KavaReflector
import com.aeonlab.toolkit.xposed.compat.XC_MethodHook
import java.lang.ref.WeakReference

class HomeSidebarFeature : BaseFeature() {
    companion object {
        const val ID = "home_sidebar"
        const val PREFS = "AeonLab_home_sidebar"
        private const val HOME = "com.tencent.mm.ui.LauncherUI"
        private val LISTS = setOf(
            "com.tencent.mm.ui.conversation.ConversationListView",
            "com.tencent.mm.ui.conversation.recycler.ConversationRecyclerView"
        )
    }

    override fun featureId() = ID
    override fun name() = "负一屏"

    override fun onFeatureInit(context: FeatureContext) {
        registerSettingsProvider(object : SimpleFeatureSettingsProvider(
            ID, "负一屏", "从首页标题栏或可选右滑手势打开卡片面板",
            FeatureSettingsProvider.CATEGORY_PRACTICAL
        ) {})
    }

    private val hooks = mutableListOf<XC_MethodHook.Unhook>()
    private val gesture = SidebarGesture()
    private var target: WeakReference<View>? = null
    private var dialog: WeakReference<Dialog>? = null
    private var entry: SidebarEntry? = null
    private var generation = 0L

    override fun onFeatureInstall(context: FeatureContext) {
        if (hooks.isNotEmpty()) return
        val home = KavaReflector.loadClass(HOME, context.hostClassLoader()) ?: return
        val touch = KavaReflector.findMethodRecursive(home, "dispatchTouchEvent", MotionEvent::class.java) ?: return
        val resume = KavaReflector.findMethodRecursive(home, "onResume") ?: return
        val pause = KavaReflector.findMethodRecursive(home, "onPause") ?: return
        val prefs = AeonLabStorage.preferences(context.hostContext(), PREFS)
        try {
            hooks += HookRegistry.get().hook(resume, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val act = param.thisObject as? Activity ?: return
                    if (act.javaClass.name != HOME) return
                    runCatching {
                        entry?.close()
                        entry = null
                        val decor = act.window.decorView as? android.widget.FrameLayout ?: return@runCatching
                        entry = SidebarEntry(act, decor, prefs, {
                            homeReady(act) && listAt(decor, decor.width / 2, decor.height / 2, Rect(), 0) != null
                        }, { showPanel(act, prefs) })
                    }.onFailure { logError("负一屏入口挂载失败", it) }
                }
            })
            hooks += HookRegistry.get().hook(pause, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val act = param.thisObject as? Activity ?: return
                    if (act.javaClass.name == HOME) reset()
                }
            })
            hooks += HookRegistry.get().hook(touch, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val act = param.thisObject as? Activity ?: return
                    if (act.javaClass.name != HOME) return
                    val event = param.args.getOrNull(0) as? MotionEvent ?: return
                    runCatching { handle(act, event, prefs) }.onFailure {
                        target = null
                        gesture.cancel()
                        logError("负一屏手势处理失败", it)
                    }
                }
            })
        } catch (e: Throwable) {
            onFeatureDestroy(context)
            throw e
        }
    }

    private fun reset() {
        entry?.close()
        entry = null
        generation++
        target = null
        gesture.cancel()
        dialog?.get()?.dismiss()
        dialog = null
    }

    override fun onFeatureDestroy(context: FeatureContext) {
        hooks.forEach { runCatching { HookRegistry.get().unhook(it) }.onFailure { logError("负一屏解绑失败", it) } }
        hooks.clear()
        Handler(Looper.getMainLooper()).post { reset() }
    }

    private fun homeReady(act: Activity) = !act.isFinishing && !act.isDestroyed &&
        act.hasWindowFocus() && WeChatApis.chatPage()?.isInChatPage() == false

    private var panelClass: Class<*>? = null
    private var panelMethod: java.lang.reflect.Method? = null
    private var panelFailed = false

    private fun panelClosed(list: View): Boolean {
        if (list.javaClass.name != "com.tencent.mm.ui.conversation.ConversationListView") return true
        return try {
            if (panelClass !== list.javaClass) {
                panelClass = list.javaClass
                panelFailed = false
                panelMethod = null
                panelMethod = KavaReflector.findMethodRecursive(list.javaClass, "k")?.takeIf {
                    it.parameterTypes.isEmpty() && it.returnType == Boolean::class.javaPrimitiveType
                }?.apply { isAccessible = true }
            }
            !panelFailed && panelMethod?.invoke(list) == false
        } catch (error: Throwable) {
            if (!panelFailed) logError("负一屏读取小程序面板状态失败", error)
            panelFailed = true
            false
        }
    }

    private fun listAt(v: View, x: Int, y: Int, rect: Rect, depth: Int): View? {
        if (depth > 24 || v !is ViewGroup || v.visibility != View.VISIBLE || v.alpha < 0.1f ||
            !v.getGlobalVisibleRect(rect) || !rect.contains(x, y)) return null
        if (v.javaClass.name in LISTS) return v.takeIf { panelClosed(it) }
        for (i in v.childCount - 1 downTo 0) {
            listAt(v.getChildAt(i), x, y, rect, depth + 1)?.let { return it }
        }
        return null
    }

    private fun handle(act: Activity, e: MotionEvent, sp: SharedPreferences) {
        val action = e.actionMasked
        if (action != MotionEvent.ACTION_DOWN && target == null) return
        val density = act.resources.displayMetrics.density
        val x = e.x / density
        val y = e.y / density
        when (action) {
            MotionEvent.ACTION_DOWN -> {
                generation++
                target = null
                gesture.cancel()
                if (x > 120f || !sp.getBoolean("swipe", false) || !sp.getBoolean("enabled", false) || !homeReady(act)) return
                val decor = act.window.decorView
                val inset = if (Build.VERSION.SDK_INT >= 29)
                    decor.rootWindowInsets?.systemGestureInsets?.left ?: 0 else 0
                val edge = maxOf(26f, inset / density + 2f)
                val width = if (sp.getBoolean("wideEdge", false)) 52f else 30f
                if (!gesture.start(x, y, edge, width)) return
                val rect = Rect()
                val px = e.x.toInt()
                val py = e.y.toInt()
                val strip = decor.findViewWithTag<View>("aeonlab:conversation-tabs-root")
                if (strip != null && strip.isShown && strip.getGlobalVisibleRect(rect) && rect.contains(px, py)) {
                    gesture.cancel()
                    return
                }
                target = listAt(decor, px, py, rect, 0)?.let(::WeakReference)
            }
            MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> {
                val end = action == MotionEvent.ACTION_UP
                val hit = gesture.step(x, y, e.pointerCount, end)
                if (!end) return
                val list = target?.get()
                target = null
                if (!hit || list == null || e.eventTime - e.downTime >= ViewConfiguration.getLongPressTimeout()) return
                val ticket = generation
                act.window.decorView.post {
                    runCatching {
                        if (hooks.isNotEmpty() && ticket == generation && list.isShown && list.isAttachedToWindow &&
                            list.rootView === act.window.decorView && homeReady(act) && panelClosed(list) &&
                            sp.getBoolean("enabled", false) && sp.getBoolean("swipe", false)) showPanel(act, sp)
                    }.onFailure { logError("负一屏打开失败", it) }
                }
            }
            else -> { target = null; gesture.cancel() }
        }
    }

    private fun showPanel(act: Activity, sp: SharedPreferences) {
        if (dialog?.get()?.isShowing == true) return
        val panel = Dialog(act, android.R.style.Theme_Material_NoActionBar)
        panel.setOwnerActivity(act)
        val dm = act.resources.displayMetrics
        fun dp(n: Int) = (n * dm.density).toInt()
        val dark = (act.resources.configuration.uiMode and 48) == 32
        val ink = if (dark) Color.WHITE else Color.rgb(26, 33, 43)
        val body = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(20))
        }
        fun card() = LinearLayout(act).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(if (dark) Color.rgb(42, 46, 54) else Color.WHITE)
                cornerRadius = dp(20).toFloat()
            }
            setPadding(dp(18), dp(14), dp(18), dp(14))
            body.addView(this, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(14) })
        }
        fun label(parent: LinearLayout, title: String, size: Float, click: (() -> Unit)? = null) {
            parent.addView(TextView(act).apply {
                text = title
                textSize = size
                setTextColor(ink)
                gravity = Gravity.CENTER_VERTICAL
                if (click != null) {
                    minimumHeight = dp(48)
                    setOnClickListener { panel.dismiss(); click() }
                }
            }, LinearLayout.LayoutParams(-1, -2))
        }
        label(body, "负一屏     ×", 22f) { }
        for (key in SidebarPolicy.order(sp.getString("order", "").orEmpty())) {
            if (!sp.getBoolean(key, true)) continue
            when (key) {
                "clock" -> card().addView(TextClock(act).apply {
                    format12Hour = "M月d日 EEEE\nh:mm a"
                    format24Hour = "M月d日 EEEE\nHH:mm"
                    textSize = 23f
                    setTextColor(ink)
                })
                "note" -> label(card(), sp.getString("signature", "").orEmpty().take(160).ifBlank { "点击这里编辑文字签名" }, 16f) {
                    SettingsUI.showFeature(act, ID)
                }
                "links" -> {
                    val links = card()
                    label(links, "工具箱设置", 17f) { SettingsUI.show(act) }
                    label(links, "插件 Agent", 17f) { SettingsUI.showScriptPluginAgent(act) }
                }
            }
        }
        label(body, "管理卡片", 15f) { SettingsUI.showFeature(act, ID) }
        val surface = if (dark) Color.rgb(21, 24, 30) else Color.rgb(239, 243, 249)
        val scroll = ScrollView(act).apply {
            setBackgroundColor(surface)
            setOnApplyWindowInsetsListener { view, insets ->
                val safe = if (Build.VERSION.SDK_INT >= 30) {
                    val bars = insets.getInsets(android.view.WindowInsets.Type.systemBars() or
                        android.view.WindowInsets.Type.displayCutout())
                    Rect(bars.left, bars.top, bars.right, bars.bottom)
                } else {
                    Rect(insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                        insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
                }
                view.setPadding(safe.left, safe.top, safe.right, safe.bottom)
                insets
            }
            addView(body)
        }
        panel.setContentView(scroll)
        panel.setCanceledOnTouchOutside(true)
        panel.window?.apply {
            setGravity(Gravity.LEFT)
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(surface))
            addFlags(android.view.WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            statusBarColor = Color.TRANSPARENT
            navigationBarColor = Color.TRANSPARENT
            if (Build.VERSION.SDK_INT >= 29) {
                isStatusBarContrastEnforced = false
                isNavigationBarContrastEnforced = false
            }
            if (Build.VERSION.SDK_INT >= 30) {
                setDecorFitsSystemWindows(false)
                val light = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
                insetsController?.setSystemBarsAppearance(if (dark) 0 else light, light)
            } else {
                val light = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
                decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                    (if (dark) 0 else light)
            }
            setLayout((act.window.decorView.width * (if (sp.getBoolean("compact", false)) 0.72f else 0.84f)).toInt(), -1)
        }
        val root = act.window.decorView
        val observer = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) { panel.dismiss() }
        }
        panel.setOnDismissListener { root.removeOnAttachStateChangeListener(observer) }
        dialog = WeakReference(panel)
        panel.show()
        scroll.requestApplyInsets()
        root.addOnAttachStateChangeListener(observer)
    }
}
