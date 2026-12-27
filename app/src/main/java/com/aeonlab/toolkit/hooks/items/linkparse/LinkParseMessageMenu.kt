package com.aeonlab.toolkit.hooks.items.linkparse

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

internal class LinkParseMessageMenu(
    private val context: FeatureContext,
    private val settings: LinkParseSettings,
    private val submit: (String, Long, WorkLinkMatcher.Match, LinkParseAction) -> Unit,
    private val notice: (String) -> Unit
) {
    private data class Binding(
        val item: WeakReference<MenuItem>, val id: Long, val talker: String,
        val match: WorkLinkMatcher.Match, val action: LinkParseAction
    )
    private val bindings = HashMap<Int, Binding>()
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
        if (clicks == 0) return false
        val creates = SingleMessageMenuLocator.menuCreateMethods(context, ::log).count { method ->
            hook(method, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (!ready || stopped || param.hasThrowable()) return
                    runCatching { create(param) }.onFailure { log("解析菜单创建失败", it) }
                }
            })
        }
        ready = creates > 0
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
        ready = false
        synchronized(bindings) { bindings.clear() }
        hooks.values.forEach { handle ->
            runCatching { HookRegistry.get().unhook(handle) }.onFailure { log("卸载解析菜单失败", it) }
        }
        hooks.clear()
    }

    private fun create(param: XC_MethodHook.MethodHookParam) {
        synchronized(bindings) { bindings.clear() }
        if (!settings.enabled()) return
        val rules = settings.mediaRules()
        if (!rules.manualVideo && !rules.manualAudio) return
        val args = param.args ?: return
        val menu = args.getOrNull(0) ?: return
        val view = args.getOrNull(1) as? View ?: return
        val native = resolveNativeMessage(view.tag) ?: return
        val id = messageId(native)
        if (id <= 0L) return
        val msg = WeChatApis.message().store()?.getMessageById(id) ?: return
        if (msg.msgId != id || msg.talker.isNullOrBlank()) return
        val match = WorkLinkMatcher.find(msg.bodyContent()) ?: return
        if (!settings.enabled(match.platform)) return
        fun bind(itemId: Int, title: String, action: LinkParseAction) {
            val item = addMenuItem(menu, view, itemId, title) ?: return
            synchronized(bindings) {
                if (!stopped) bindings[itemId] = Binding(WeakReference(item), id, msg.talker, match, action)
            }
        }
        if (rules.manualVideo) bind(VIDEO_ID, "解析视频", LinkParseAction.VIDEO)
        if (rules.manualAudio) bind(AUDIO_ID, "解析音频", LinkParseAction.AUDIO)
    }

    private fun click(param: XC_MethodHook.MethodHookParam) {
        val item = param.args?.firstNotNullOfOrNull { it as? MenuItem } ?: return
        if (item.itemId != VIDEO_ID && item.itemId != AUDIO_ID) return
        val binding = synchronized(bindings) {
            val current = bindings[item.itemId] ?: return
            if (current.item.get() !== item) return
            bindings.clear()
            current
        }
        if (stopped || !settings.permitsManual(binding.match.platform, binding.action)) return
        val msg = WeChatApis.message().store()?.getMessageById(binding.id)
        if (msg == null || msg.msgId != binding.id || msg.talker != binding.talker ||
            WorkLinkMatcher.find(msg.bodyContent()) != binding.match) {
            notice("消息已变化，请重新长按")
            return
        }
        submit(binding.talker, binding.id, binding.match, binding.action)
    }

    private fun messageId(message: Any): Long {
        val value = KavaReflector.invokeMethod(message, "getMsgId") as? Number
            ?: KavaReflector.invokeMethod(message, "getMsgID") as? Number
            ?: KavaReflector.readField(message, "field_msgId") as? Number
            ?: KavaReflector.readField(message, "msgId") as? Number
        return value?.toLong() ?: 0L
    }

    private fun resolveNativeMessage(source: Any?): Any? {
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

    private fun isNativeMessageClass(clazz: Class<*>): Boolean =
        clazz.name.startsWith("com.tencent.mm.storage.")

    private fun addMenuItem(menu: Any, view: View, id: Int, title: String): MenuItem? {
        (KavaReflector.invokeMethod(menu, "findItem", id) as? MenuItem)?.let { return it.takeIf { existing -> existing.title?.toString() == title } }
        val groupId = readMenuGroupId(menu)
        val iconRes = menuIconResId(view)
        if (iconRes != 0) {
            val method = KavaReflector.declaredMethods(menu.javaClass).firstOrNull { candidate ->
                val types = candidate.parameterTypes
                candidate.name == "c" && types.size == 5 &&
                    types[0] == Integer.TYPE && types[1] == Integer.TYPE && types[2] == Integer.TYPE &&
                    types[3].isAssignableFrom(String::class.java) && types[4] == Integer.TYPE
            }
            if (KavaReflector.invokeSuccessfully(method, menu, groupId, id, 0, title, iconRes)) {
                return KavaReflector.invokeMethod(menu, "findItem", id) as? MenuItem
            }
        }
        val added = KavaReflector.invokeMethod(menu, "add", groupId, id, 0, title)
            ?: KavaReflector.invokeMethod(menu, "add", groupId, id, 0, title as CharSequence)
        if (added is MenuItem) {
            if (iconRes != 0) runCatching { added.setIcon(iconRes) }
            return added
        }
        val fallback = KavaReflector.invokeMethod(menu, "f", id, title)
            ?: KavaReflector.invokeMethod(menu, "f", id, title as CharSequence)
        return (fallback as? MenuItem)
            ?: KavaReflector.invokeMethod(menu, "findItem", id) as? MenuItem
    }

    private fun readMenuGroupId(menu: Any): Int {
        val size = (KavaReflector.invokeMethod(menu, "size") as? Number)?.toInt() ?: 0
        for (index in 0 until size) {
            val item = KavaReflector.invokeMethod(menu, "getItem", index) as? MenuItem ?: continue
            return item.groupId
        }
        return 0
    }

    private fun menuIconResId(view: View): Int {
        val resources = view.context.resources
        val packageName = view.context.packageName
        for (type in arrayOf("raw", "drawable")) {
            val id = resources.getIdentifier("icons_filled_download", type, packageName)
            if (id != 0) return id
        }
        return 0
    }


    private companion object {
        const val VIDEO_ID = 0x6A4C7101
        const val AUDIO_ID = 0x6A4C7102
    }
}
