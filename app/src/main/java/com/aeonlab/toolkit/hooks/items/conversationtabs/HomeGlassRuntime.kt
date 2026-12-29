package com.aeonlab.toolkit.hooks.items.conversationtabs

import android.app.Activity
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.ViewGroup
import android.view.ViewTreeObserver
import com.aeonlab.toolkit.hooks.core.HookRegistry
import com.aeonlab.toolkit.utils.KavaReflector
import com.aeonlab.toolkit.xposed.compat.XC_MethodHook
import java.lang.ref.WeakReference

internal class HomeGlassRuntime(
    private val prefs: SharedPreferences,
    private val log: (String, Throwable?) -> Unit
) {
    private val main = Handler(Looper.getMainLooper())
    private val hooks = mutableListOf<XC_MethodHook.Unhook>()
    private val rows = HomeCardRows()
    private val wallpaper = HomeWallpaper()
    private var owner = WeakReference<Activity>( null )
    private var drawHook: XC_MethodHook.Unhook? = null
    private var observer: ViewTreeObserver? = null
    private var pager: ViewGroup? = null
    private var page: ViewGroup? = null
    private var list: ViewGroup? = null
    private var nextSearch = 0L
    private var rounded = false
    private var sample = false
    @Volatile private var closed = false
    private var failed = false

    private val changes = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == null || key in setOf("enabled", "homeRows", "wallpaper", "round")) {
            main.post { if (!closed) refresh() }
        }
    }

    fun install(loader: ClassLoader) {
        val home = KavaReflector.loadClass("com.tencent.mm.ui.LauncherUI", loader) ?: return
        val resume = KavaReflector.findMethodRecursive(home, "onResume") ?: return
        val pause = KavaReflector.findMethodRecursive(home, "onPause") ?: return
        try {
            hooks += HookRegistry.get().hook(resume, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val activity = param.thisObject as? Activity ?: return
                    if (closed || activity.javaClass != home || param.hasThrowable()) return
                    if (owner.get() !== activity) stop()
                    owner = WeakReference(activity)
                    refresh()
                }
            })
            hooks += HookRegistry.get().hook(pause, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    if (param.thisObject !== owner.get()) return
                    owner.clear()
                    stop()
                }
            })
            prefs.registerOnSharedPreferenceChangeListener(changes)
        } catch (error: Throwable) {
            close()
            log("首页玻璃生命周期安装失败", error)
        }
    }

    private fun refresh() {
        if (closed) return
        runCatching {
            val decor = owner.get()?.window?.decorView as? ViewGroup
            if (decor == null || !prefs.getBoolean("enabled", false) ||
                !prefs.getBoolean("homeRows", false)) {
                stop()
                return
            }
            rounded = prefs.getBoolean("round", false)
            sample = prefs.getBoolean("wallpaper", true)
            if (!sample) wallpaper.clear()
            val tree = decor.viewTreeObserver
            if (!tree.isAlive) { stop(); return }
            if (observer !== tree) {
                stop()
                observer = tree
                tree.addOnPreDrawListener(before)
            }
            decor.postInvalidateOnAnimation()
        }.onFailure { stop(); log("首页玻璃绑定失败", it) }
    }

    private val before = ViewTreeObserver.OnPreDrawListener {
        if (!closed && !failed) runCatching { sync() }.onFailure { fail(it) }
        true
    }

    private fun sync() {
        val activity = owner.get()
        val decor = activity?.window?.decorView as? ViewGroup
        if (activity == null || activity.isDestroyed || activity.isFinishing ||
            decor == null || !decor.isAttachedToWindow) { stop(); return }
        val now = SystemClock.uptimeMillis()
        if (pager?.isAttachedToWindow == false || list?.isAttachedToWindow == false) {
            pager = null
            list = null
            nextSearch = 0L
        }
        val search = now >= nextSearch
        if (search) pager = HomePageTargets.find(decor, true)
        val visible = pager?.let(HomePageTargets::page)
        if (visible !== page || search) {
            page = visible
            list = visible?.let { HomePageTargets.find(it, false) }
            nextSearch = now + if (list == null) 200L else 1500L
        }
        val target = list
        if (target == null || !target.isShown || target.rootView !== decor) {
            rows.clear()
            return
        }
        if (drawHook == null) {
            val method = KavaReflector.findMethodRecursive(ViewGroup::class.java,
                "dispatchDraw", Canvas::class.java) ?: error("未找到容器绘制方法")
            drawHook = HookRegistry.get().hook(method, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    if (closed || failed || Looper.myLooper() !== Looper.getMainLooper()) return
                    val row = param.thisObject as? ViewGroup ?: return
                    if (row.parent !== list || list == null) return
                    val canvas = param.args.getOrNull(0) as? Canvas ?: return
                    runCatching { rows.draw(row, canvas) }.onFailure { fail(it) }
                }
            })
        }
        val night = (decor.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        rows.sync(decor, target, wallpaper.resolve(decor, sample), night, rounded)
    }

    private fun fail(error: Throwable) {
        if (failed) return
        failed = true
        main.post { stop(); log("首页玻璃绘制已暂停", error) }
    }

    private fun release(hook: XC_MethodHook.Unhook) {
        runCatching { HookRegistry.get().unhook(hook) }
            .onFailure { log("首页玻璃解绑失败", it) }
    }

    private fun stop() {
        observer?.takeIf { it.isAlive }?.removeOnPreDrawListener(before)
        observer = null
        list = null
        page = null
        pager = null
        nextSearch = 0L
        drawHook?.let(::release)
        drawHook = null
        rows.clear()
        wallpaper.clear()
        failed = false
    }

    fun close() {
        closed = true
        prefs.unregisterOnSharedPreferenceChangeListener(changes)
        hooks.forEach(::release)
        hooks.clear()
        if (Looper.myLooper() === Looper.getMainLooper()) {
            owner.clear()
            stop()
        } else main.post { owner.clear(); stop() }
    }
}
