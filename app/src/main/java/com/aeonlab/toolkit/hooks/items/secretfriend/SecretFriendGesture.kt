package com.aeonlab.toolkit.hooks.items.secretfriend

import android.content.Context
import android.content.ContextWrapper
import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.TextView
import com.aeonlab.toolkit.xposed.compat.XC_MethodHook
import com.aeonlab.toolkit.utils.KavaReflector
import java.lang.ref.WeakReference

/**
 * 密友顶部标题手势：
 *  - Hook HomeUI#A(Z)V（8.0.81）或 #w(Z)V（设备 8.0.49 字节码已核对）
 *  - 读取标题字段 `e` 的 TextView
 *  - 长按 2 秒 / 500ms 内双击标题，切换密友的临时显示与隐藏
 *
 * 长按监听返回 true，吃掉微信标题栏自己的长按菜单；触摸监听返回 false，不改变微信原始点击。
 */
object SecretFriendGesture {
    private const val TAG = "sf-gesture"
    private const val HOME_UI = "com.tencent.mm.ui.HomeUI"
    private val TITLE_METHODS = listOf("A", "w")
    private const val TITLE_FIELD = "e"
    private const val LONG_PRESS_MS = 2000L
    private const val DOUBLE_TAP_WINDOW_MS = 500L

    private val main = Handler(Looper.getMainLooper())
    private val mainTitles = setOf("微信", "WeChat")

    @Volatile
    private var installed = false

    @Volatile
    private var classLoader: ClassLoader? = null

    private var titleRef: WeakReference<TextView>? = null
    private var longTask: Runnable? = null
    private var pressed = false
    private var tapCount = 0
    private var lastTapAt = 0L
    private var lastEventTime = -1L
    private var lastEventAction = -1
    private var lastEventView: WeakReference<View>? = null

    @Synchronized
    fun install(cl: ClassLoader): String {
        if (installed) return "已安装"
        classLoader = cl
        val fallback = installTitleTouchFallback()
        val homeUi = SecretFriendHooks.loadClass(cl, HOME_UI)
        val method = homeUi?.let { owner ->
            TITLE_METHODS.firstNotNullOfOrNull { name ->
                KavaReflector.findMethodRecursive(owner, name, Boolean::class.javaPrimitiveType!!)
                    ?.takeIf { it.returnType == Void.TYPE }
            }
        }
        if (method == null) {
            check(fallback) { "标题触摸入口与 HomeUI 标题锚点均不可用" }
            installed = true
            return "LauncherUI 标题触摸兼容入口"
        }
        if (!SecretFriendHooks.hook(method, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    runCatching {
                        val title = KavaReflector.readField(param.thisObject, TITLE_FIELD) as? TextView
                            ?: return
                        val text = title.text?.toString().orEmpty()
                        if (text.isBlank()) return
                        val lower = text.lowercase()
                        if (!lower.startsWith("微信") && !lower.startsWith("wechat")) return
                        attachTitle(title)
                    }.onFailure { SecretFriendLog.w("$TAG: 标题挂载失败 ${it.message}") }
                }
            })
        ) {
            check(fallback) { "HomeUI#${method.name} 挂载失败" }
        }
        installed = true
        SecretFriendLog.i("$TAG: 挂载 HomeUI#${method.name}（长按 2s / 双击切换密友显隐）")
        return "HomeUI#${method.name}"
    }

    /** Observe delivery without replacing WeChat's own click/touch listeners. */
    private fun installTitleTouchFallback(): Boolean {
        val dispatch = KavaReflector.findMethodRecursive(
            View::class.java, "dispatchTouchEvent", MotionEvent::class.java
        ) ?: return false
        return SecretFriendHooks.hook(dispatch, object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val title = param.thisObject as? TextView ?: return
                if (!SecretFriendState.masterOn() || !title.isShown) return
                val text = title.text?.toString()?.trim().orEmpty()
                if (mainTitles.none { text.equals(it, true) ||
                    text.startsWith("$it(", true) || text.startsWith("$it（", true) }) return
                var context: Context = title.context
                repeat(12) {
                    if (context is Activity || context !is ContextWrapper) return@repeat
                    val next = (context as ContextWrapper).baseContext
                    if (next === context) return@repeat
                    context = next
                }
                val activity = context as? Activity ?: return
                if (activity.javaClass.name != "com.tencent.mm.ui.LauncherUI") return
                val position = IntArray(2)
                title.getLocationOnScreen(position)
                if (position[1] < 0 || position[1] > (200 * title.resources.displayMetrics.density).toInt()) return
                val event = param.args.firstOrNull() as? MotionEvent ?: return
                // Fallback must also consume the native long-click menu, otherwise
                // it can cancel delivery before our two-second hold completes.
                if (event.actionMasked == MotionEvent.ACTION_DOWN) attachTitle(title)
                runCatching { onTouch(title, event) }
                    .onFailure { SecretFriendLog.w("$TAG: 标题触摸兼容入口失败 ${it.message}") }
            }
        })
    }
    @JvmStatic
    fun installEarly(context: Context, cl: ClassLoader) {
        SecretFriendRuntime.init(context)
        runCatching { install(cl) }
            .onFailure { SecretFriendLog.w("$TAG: 早期安装失败 ${it.message}") }
    }

    private fun attachTitle(title: TextView) {
        if (titleRef?.get() === title) return
        titleRef = WeakReference(title)
        cancelLong()
        pressed = false
        tapCount = 0
        lastTapAt = 0L
        title.setOnLongClickListener { true }
        title.setOnTouchListener { view, event ->
            runCatching { onTouch(view, event) }
            false
        }
        SecretFriendLog.i("$TAG: 标题 TextView 已挂载: ${title.text}")
    }

    private fun onTouch(view: View, event: MotionEvent) {
        if (!SecretFriendPrefs.getBool(SecretFriendKeys.SF_TRIPLE_TAP, SecretFriendKeys.DEFAULT_TRIPLE_TAP)) {
            return
        }
        if (event.eventTime == lastEventTime &&
            event.actionMasked == lastEventAction && lastEventView?.get() === view) return
        lastEventTime = event.eventTime
        lastEventAction = event.actionMasked
        lastEventView = WeakReference(view)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressed = true
                longTask?.let { main.removeCallbacks(it) }
                val task = Runnable {
                    if (!pressed) return@Runnable
                    pressed = false
                    tapCount = 0
                    lastTapAt = 0L
                    SecretFriendLog.i("$TAG: 长按 2 秒触发")
                    toggleVisibility()
                }
                longTask = task
                main.postDelayed(task, LONG_PRESS_MS)

                val now = SystemClock.uptimeMillis()
                if (now - lastTapAt <= DOUBLE_TAP_WINDOW_MS) {
                    tapCount++
                } else {
                    tapCount = 1
                }
                lastTapAt = now
                if (tapCount >= 2) {
                    tapCount = 0
                    lastTapAt = 0L
                    pressed = false
                    cancelLong()
                    SecretFriendLog.i("$TAG: 双击触发")
                    toggleVisibility()
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                pressed = false
                cancelLong()
            }
        }
    }

    private fun cancelLong() {
        longTask?.let { main.removeCallbacks(it) }
        longTask = null
    }

    private fun toggleVisibility() {
        if (!SecretFriendState.masterOn()) return
        if (SecretFriendState.hidden().isEmpty()) {
            SecretFriendLog.i("$TAG: 名单为空，忽略切换")
            return
        }
        if (SecretFriendState.isTemporarilyShown()) {
            SecretFriendState.hideNow()
            SecretFriendLog.i("$TAG: 恢复隐藏")
        } else {
            val minutes = SecretFriendPrefs.getInt(SecretFriendKeys.SF_SHOW_MINUTES, 10).coerceIn(1, 24 * 60)
            SecretFriendState.showFor(minutes)
            SecretFriendLog.i("$TAG: 临时显示 $minutes 分钟")
        }
        SecretFriendRuntime.refreshHome(classLoader)
    }
}
