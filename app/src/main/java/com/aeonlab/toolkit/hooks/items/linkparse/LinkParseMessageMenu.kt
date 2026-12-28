package com.aeonlab.toolkit.hooks.items.linkparse

import android.app.Activity
import android.app.AlertDialog
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.BitmapDrawable
import android.os.Handler
import android.os.Looper
import android.view.MenuItem
import android.view.View
import com.aeonlab.toolkit.hooks.api.core.WeChatApis
import com.aeonlab.toolkit.hooks.api.message.SingleMessageMenuLocator
import com.aeonlab.toolkit.hooks.core.FeatureContext
import com.aeonlab.toolkit.hooks.core.HookRegistry
import com.aeonlab.toolkit.utils.HLog
import com.aeonlab.toolkit.utils.KavaReflector
import com.aeonlab.toolkit.xposed.compat.XC_MethodHook
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.lang.ref.WeakReference
import java.util.Collections
import java.util.IdentityHashMap

internal class LinkParseMessageMenu(
    private val context: FeatureContext,
    private val settings: LinkParseSettings,
    private val submit: (String, Long, WorkLinkMatcher.Match, LinkParseAction) -> Unit,
    private val notice: (String) -> Unit
) {
    private data class Binding(
        val id: Long, val talker: String,
        val match: WorkLinkMatcher.Match, val view: WeakReference<View>
    )
    private val main = Handler(Looper.getMainLooper())
    private var chooser: WeakReference<AlertDialog>? = null
    private val bindings = HashMap<Int, Binding>()
    private var lastMenu: WeakReference<Any>? = null
    private var lastBase = 0
    private val reported = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private fun trace(stage: String) {
        if (reported.add(stage)) log("解析菜单：$stage", null)
    }
    private val hooks = HashMap<Method, XC_MethodHook.Unhook>()
    @Volatile private var stopped = false
    @Volatile private var ready = false

    private fun log(text: String, error: Throwable?) {
        if (error == null) HLog.e("[Hchat:LinkParse] $text")
        else HLog.e("[Hchat:LinkParse] $text", error)
    }

    @Synchronized
    fun install(): Boolean {
        if (stopped) return false
        if (ready) return true
        val clicks = SingleMessageMenuLocator.menuClickMethods(context, ::log).count { method ->
            hook(method, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    if (!ready || stopped) return
                    runCatching { click(param) }.onFailure { log("解析菜单点击失败", it) }
                }
            })
        }
        if (clicks == 0) { trace("点击定位未就绪"); return false }
        val creates = SingleMessageMenuLocator.menuCreateMethods(context, ::log).count { method ->
            hook(method, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (!ready || stopped || param.hasThrowable()) return
                    runCatching { create(param) }.onFailure { log("解析菜单创建失败", it) }
                }
            })
        }
        ready = creates > 0
        trace(if (ready) "安装成功" else "创建定位未就绪")
        return ready
    }

    private fun hook(method: Method, callback: XC_MethodHook): Boolean {
        if (method in hooks) return true
        if (Modifier.isAbstract(method.modifiers) || method.declaringClass.isInterface) return false
        return runCatching {
            hooks[method] = HookRegistry.get().hook(KavaReflector.accessible(method) ?: method, callback)
            true
        }.getOrElse { log("安装解析菜单失败", it); false }
    }

    @Synchronized
    fun destroy() {
        stopped = true
        main.post {
            runCatching { chooser?.get()?.dismiss() }
            chooser = null
        }
        ready = false
        synchronized(bindings) { bindings.clear() }
        hooks.values.forEach { handle ->
            runCatching { HookRegistry.get().unhook(handle) }.onFailure { log("卸载解析菜单失败", it) }
        }
        hooks.clear()
    }

    private fun create(param: XC_MethodHook.MethodHookParam) {
        val previous = synchronized(bindings) {
            val old = bindings.values.firstOrNull()
            bindings.clear()
            old
        }
        if (!settings.enabled()) return
        val rules = settings.mediaRules()
        if (!rules.manualVideo && !rules.manualAudio) return
        val args = param.args ?: return
        val menu = args.getOrNull(0) ?: return
        val view = args.getOrNull(1) as? View ?: return
        val native = directMessage(view.tag) ?: resolveNativeMessage(view.tag)
            ?: resolveNativeMessage(args.getOrNull(2))
        if (native == null) { trace("未定位到原生消息"); return }
        val id = messageId(native).takeIf { it > 0L } ?: nativeMessageId(native)
        if (id <= 0L) { trace("消息 ID 不可用"); return }
        val msg = WeChatApis.message().store()?.getMessageById(id)
        if (msg == null) { trace("消息读取失败"); return }
        if (msg.msgId != id || msg.talker.isNullOrBlank()) { trace("消息校验失败"); return }
        val match = WorkLinkMatcher.find(msg.bodyContent(), settings::enabled)
        if (match == null) { trace("正文未含已启用平台作品链接"); return }
        if (!settings.enabled(match.platform)) { trace("平台未启用"); return }
        val base = synchronized(bindings) {
            if (previous == null || previous.id != id || previous.talker != msg.talker ||
                previous.match != match || lastMenu?.get() !== menu || lastBase == 0 ||
                KavaReflector.invokeMethod(menu, "findItem", lastBase) == null) {
                lastMenu = WeakReference(menu)
                lastBase = nextBase.getAndIncrement()
            }
            lastBase
        }
        val item = addMenuItem(menu, view, base, "解析") ?: run {
            trace("菜单添加失败")
            return
        }
        synchronized(bindings) {
            if (!stopped) bindings[base] = Binding(id, msg.talker, match, WeakReference(view))
        }
        trace("菜单已添加")
        moveMessageItemsToFront(menu, listOf(item))
    }

    private fun click(param: XC_MethodHook.MethodHookParam) {
        val item = param.args?.firstNotNullOfOrNull { it as? MenuItem } ?: return
        // Each menu has distinct IDs, so rewrapped items work but stale clicks cannot select a newer binding.
        val binding = synchronized(bindings) {
            val current = bindings[item.itemId] ?: return
            param.result = null
            bindings.clear()
            current
        }
        main.post {
            if (stopped) return@post
            runCatching { showChooser(binding) }.onFailure {
                log("打开解析选项失败", it)
                notice("无法打开解析选项，请重新长按")
            }
        }
    }

    private fun activityOf(view: View?): Activity? {
        var current = view?.context ?: return null
        repeat(16) {
            val owner = current as? Activity
            if (owner != null) return owner.takeUnless { it.isFinishing || it.isDestroyed }
            current = (current as? ContextWrapper)?.baseContext ?: return null
        }
        return null
    }

    private fun showChooser(binding: Binding) {
        val activity = activityOf(binding.view.get()) ?: run {
            notice("聊天页面已变化，请重新长按")
            return
        }
        val options = listOf(
            LinkParseAction.VIDEO to "提取视频",
            LinkParseAction.AUDIO to "提取音频"
        ).filter { settings.permitsManual(binding.match.platform, it.first) }
        if (options.isEmpty()) return
        chooser?.get()?.dismiss()
        var selected = false
        val dialog = AlertDialog.Builder(activity)
            .setTitle("解析作品")
            .setItems(options.map { it.second }.toTypedArray()) { source, index ->
                if (!selected && !stopped && chooser?.get() === source &&
                    !activity.isFinishing && !activity.isDestroyed && index in options.indices) {
                    selected = true
                    runCatching { choose(binding, options[index].first) }.onFailure {
                        log("手动解析选择失败", it)
                        notice("解析失败，请重新长按")
                    }
                }
            }
            .setNegativeButton("取消", null)
            .create()
        dialog.setOnDismissListener { if (chooser?.get() === it) chooser = null }
        chooser = WeakReference(dialog)
        dialog.show()
    }

    private fun choose(binding: Binding, action: LinkParseAction) {
        if (stopped || !settings.permitsManual(binding.match.platform, action)) return
        val msg = WeChatApis.message().store()?.getMessageById(binding.id)
        if (msg == null || msg.msgId != binding.id || msg.talker != binding.talker ||
            WorkLinkMatcher.find(msg.bodyContent(), settings::enabled) != binding.match) {
            notice("消息已变化，请重新长按")
            return
        }
        submit(binding.talker, binding.id, binding.match, action)
    }

    private fun messageId(message: Any): Long {
        val value = KavaReflector.invokeMethod(message, "getMsgId") as? Number
            ?: KavaReflector.invokeMethod(message, "getMsgID") as? Number
            ?: KavaReflector.readField(message, "field_msgId") as? Number
            ?: KavaReflector.readField(message, "msgId") as? Number
        return value?.toLong() ?: 0L
    }

    private fun directMessage(source: Any?): Any? {
        val tag = if (source is View) source.tag else source
        if (tag == null) return null
        if (isLikelyNativeMessage(tag) && messageId(tag) > 0L) return tag

        var current: Class<*>? = tag.javaClass
        while (current != null && current != Any::class.java) {
            for (field in KavaReflector.declaredFields(current)) {
                if (KavaReflector.isStatic(field) || !isNativeMessageClass(field.type)) continue
                val value = KavaReflector.readField(field, tag) ?: continue
                if (messageId(value) > 0L) return value
            }
            current = current.superclass
        }

        current = tag.javaClass
        while (current != null && current != Any::class.java) {
            for (method in KavaReflector.declaredMethods(current)) {
                if (KavaReflector.isStatic(method) || method.parameterTypes.isNotEmpty()) continue
                if (!isNativeMessageClass(method.returnType)) continue
                val value = KavaReflector.invoke(method, tag) ?: continue
                if (messageId(value) > 0L) return value
            }
            current = current.superclass
        }
        return null
    }

    private fun isLikelyNativeMessage(value: Any): Boolean {
        return isNativeMessageClass(value.javaClass) && messageId(value) > 0L
    }



    private fun moveMessageItemsToFront(menu: Any, itemsToMove: List<MenuItem>) {
        if (itemsToMove.isEmpty()) return
        var current: Class<*>? = menu.javaClass
        while (current != null && current != Any::class.java) {
            for (field in KavaReflector.declaredFields(current)) {
                if (!List::class.java.isAssignableFrom(field.type)) continue
                @Suppress("UNCHECKED_CAST")
                val items = KavaReflector.readField(field, menu) as? MutableList<Any?> ?: continue
                itemsToMove.asReversed().forEach { item ->
                    val index = items.indexOfFirst {
                        it === item || (it as? MenuItem)?.itemId == item.itemId
                    }
                    if (index > 0) {
                        val moved = items.removeAt(index)
                        items.add(0, moved)
                    }
                }
                if (items.any { it is MenuItem }) return
            }
            current = current.superclass
        }
    }

    private fun resolveNativeMessage(source: Any?): Any? {
        val visited = Collections.newSetFromMap(IdentityHashMap<Any, Boolean>())
        return resolveNativeMessage(source, visited, 0)
    }

    private fun resolveNativeMessage(source: Any?, visited: MutableSet<Any>, depth: Int): Any? {
        if (source == null || depth > 5 || visited.size >= 96 || !visited.add(source)) return null
        if (isNativeMessage(source) && nativeMessageId(source) > 0L) return source
        if (source is View) return resolveNativeMessage(source.tag, visited, depth + 1)
        if (source is Array<*>) {
            source.forEach { item ->
                resolveNativeMessage(item, visited, depth + 1)?.let { return it }
            }
            return null
        }
        if (source is Collection<*>) {
            source.forEach { item ->
                resolveNativeMessage(item, visited, depth + 1)?.let { return it }
            }
            return null
        }
        val className = source.javaClass.name
        if (className.startsWith("java.") || className.startsWith("android.")) return null
        var current: Class<*>? = source.javaClass
        while (current != null && current != Any::class.java) {
            for (field in KavaReflector.declaredFields(current)) {
                if (Modifier.isStatic(field.modifiers) || field.type.isPrimitive ||
                    field.type == String::class.java
                ) continue
                val value = KavaReflector.readField(field, source) ?: continue
                resolveNativeMessage(value, visited, depth + 1)?.let { return it }
            }
            current = current.superclass
        }
        return null
    }

    private fun isNativeMessage(value: Any): Boolean = isNativeMessageClass(value.javaClass)

    private fun isNativeMessageClass(clazz: Class<*>): Boolean =
        clazz.name.startsWith("com.tencent.mm.storage.")

    private fun nativeMessageId(message: Any): Long {
        KavaReflector.declaredMethods(message.javaClass).firstOrNull { method ->
            method.parameterCount == 0 &&
                (method.name == "getMsgId" || method.name == "getMsgID" || method.name == "getId") &&
                (method.returnType == Long::class.javaPrimitiveType || method.returnType == Long::class.java)
        }?.let { method ->
            (KavaReflector.invoke(method, message) as? Number)?.toLong()?.let { return it }
        }
        return listOf("field_msgId", "msgId", "msgID", "id")
            .firstNotNullOfOrNull { name ->
                (KavaReflector.readField(message, name) as? Number)?.toLong()
            }
            ?: 0L
    }

    private fun addMenuItem(menu: Any, view: View, id: Int, title: String): MenuItem? {
        fun find() = KavaReflector.invokeMethod(menu, "findItem", id) as? MenuItem
        find()?.let { return it.takeIf { existing -> existing.title?.toString() == title } }
        val item = (KavaReflector.invokeMethod(menu, "add", readMenuGroupId(menu), id, 0, title) as? MenuItem)
            ?: find() ?: return null
        runCatching { item.title = title }
        runCatching { item.setIcon(parseIcon(view)) }.onFailure {
            runCatching { item.setIcon(android.R.drawable.stat_sys_download) }
        }
        return item
    }
    private fun readMenuGroupId(menu: Any): Int {
        val size = (KavaReflector.invokeMethod(menu, "size") as? Number)?.toInt() ?: 0
        for (index in 0 until size) {
            val item = KavaReflector.invokeMethod(menu, "getItem", index) as? MenuItem ?: continue
            return item.groupId
        }
        return 0
    }

    private fun parseIcon(view: View): BitmapDrawable {
        val res = view.resources
        val size = (24f * res.displayMetrics.density + 0.5f).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(size / 24f, size / 24f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            strokeWidth = 1.8f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            style = Paint.Style.STROKE
        }
        canvas.drawPath(Path().apply {
            moveTo(11f, 19f); lineTo(5f, 19f); quadTo(2f, 19f, 2f, 16f)
            lineTo(2f, 7f); quadTo(2f, 4f, 5f, 4f)
            lineTo(19f, 4f); quadTo(22f, 4f, 22f, 7f); lineTo(22f, 10f)
            moveTo(18f, 13f); lineTo(18f, 21f)
            moveTo(14.5f, 17.5f); lineTo(18f, 21f); lineTo(21.5f, 17.5f)
        }, paint)
        paint.style = Paint.Style.FILL
        canvas.drawPath(Path().apply {
            moveTo(8f, 8f); lineTo(14f, 11.5f); lineTo(8f, 15f); close()
        }, paint)
        return BitmapDrawable(res, bitmap)
    }

    private companion object {
        val nextBase = java.util.concurrent.atomic.AtomicInteger(0x6A4C7100)
    }
}
