package com.aeonlab.toolkit.hooks.items.videotovoice

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.media.MediaMetadataRetriever
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MenuItem
import android.view.View
import android.widget.Toast
import com.aeonlab.toolkit.hooks.api.core.WeChatApis
import com.aeonlab.toolkit.hooks.api.media.WeChatVideoApi
import com.aeonlab.toolkit.hooks.api.message.SingleMessageMenuLocator
import com.aeonlab.toolkit.hooks.api.model.WeChatMessageTypes
import com.aeonlab.toolkit.hooks.core.FeatureContext
import com.aeonlab.toolkit.xposed.compat.XC_MethodHook
import com.aeonlab.toolkit.xposed.compat.XC_MethodHook.MethodHookParam
import com.aeonlab.toolkit.hooks.core.HookRegistry
import com.aeonlab.toolkit.hooks.items.selectedmessages.SelectedMessageContactRepository
import com.aeonlab.toolkit.hooks.items.selectedmessages.SelectedMessageSnapshot
import com.aeonlab.toolkit.ui.miuix.VoiceForwardMiuixDialog
import com.aeonlab.toolkit.utils.HLog
import com.aeonlab.toolkit.utils.KavaReflector
import java.io.File
import java.lang.ref.WeakReference
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** 视频转语音：长按聊天里的视频消息，进入已有裁剪、分割和收件人选择页，由用户确认发送。 */
internal class VideoToVoiceRuntime(
    private val context: FeatureContext,
    private val logger: (String, Throwable?) -> Unit
) {
    private val main = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "Hchat-VideoToVoice").apply { isDaemon = true }
    }
    private val hookedMethods = Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap<Method, Boolean>())
    private val bindings = Collections.synchronizedMap(WeakHashMap<MenuItem, VideoBinding>())
    private val bindingsByGroup = Collections.synchronizedMap(WeakHashMap<Int, VideoBinding>())

    @Synchronized
    fun install(): Boolean {
        val createHooked = SingleMessageMenuLocator.menuCreateMethods(context, logger).count { method ->
            hook(method, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    addMenu(param)
                }
            })
        }
        val clickHooked = SingleMessageMenuLocator.menuClickMethods(context, logger).count { method ->
            hook(method, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    handleClick(param)
                }
            })
        }
        if (createHooked <= 0) logger("视频转语音菜单创建Hook未安装", null)
        if (clickHooked <= 0) logger("视频转语音菜单点击Hook未安装", null)
        return createHooked > 0 && clickHooked > 0
    }

    fun destroy() {
        bindings.clear()
        bindingsByGroup.clear()
        executor.shutdownNow()
    }

    private fun hook(method: Method, callback: XC_MethodHook): Boolean {
        if (Modifier.isAbstract(method.modifiers) || method.declaringClass.isInterface) return false
        if (!hookedMethods.add(method)) return true
        return runCatching {
            HookRegistry.get().hook(KavaReflector.accessible(method) ?: method, callback)
            true
        }.getOrElse {
            hookedMethods.remove(method)
            logger("视频转语音Hook安装失败: " + method.toGenericString(), it)
            false
        }
    }

    private fun addMenu(param: MethodHookParam) {
        bindings.clear()
        bindingsByGroup.clear()
        val args = param.args ?: return
        val menu = args.getOrNull(0) ?: return
        val view = args.getOrNull(1) as? View ?: return
        val nativeMessage = resolveNativeMessage(view.tag) ?: return
        if (nativeMessageType(nativeMessage) != WeChatMessageTypes.VIDEO) return
        if (!VideoToVoiceSettings.enabled(context.hostContext())) return
        val groupId = readMenuGroupId(menu)
        if (findMenuItem(menu, MENU_ITEM_ID) != null) return
        val item = addIconMenuItem(menu, view, groupId, MENU_ITEM_ID, MENU_TITLE) ?: return
        val binding = VideoBinding(nativeMessage, WeakReference(view))
        bindings[item] = binding
        bindingsByGroup[groupId] = binding
    }

    private fun handleClick(param: MethodHookParam) {
        val item = param.args?.firstNotNullOfOrNull { it as? MenuItem } ?: return
        if (item.itemId != MENU_ITEM_ID) return
        val binding = bindings.remove(item) ?: bindingsByGroup.remove(item.groupId) ?: return
        bindings.clear()
        bindingsByGroup.clear()
        val activity = findActivity(binding.view.get()?.context)
            ?: (WeChatApis.currentActivity()?.currentActivity() as? Activity)
        val snapshot = runCatching { SelectedMessageSnapshot.fromNative(binding.nativeMessage) }.getOrNull()
        if (snapshot == null) {
            toast(activity, "无法读取该视频消息")
            return
        }
        if (activity == null || !VideoToVoiceSettings.enabled(context.hostContext())) return
        executor.execute {
            val path = runCatching { resolveVideoPath(snapshot) }.getOrNull()
            main.post {
                if (activity.isDestroyed || activity.isFinishing || !activity.window.decorView.isAttachedToWindow || executor.isShutdown) return@post
                if (path.isNullOrBlank()) toast(activity, "无法取得视频，请先播放后重试")
                else if (!com.aeonlab.toolkit.ui.miuix.ChatVideoInput.open(activity, path)) toast(activity, "无法打开音频转换页")
            }
        }
    }
    private fun resolveVideoPath(snapshot: SelectedMessageSnapshot): String {
        val videos = WeChatApis.media()?.videos() ?: return ""
        val candidates = listOf(snapshot.retransmit?.fileName.orEmpty(), snapshot.imagePath,
            KavaReflector.readField(snapshot.nativeMessage, "field_imgPath")?.toString().orEmpty())
            .map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        for (token in candidates) {
            val path = runCatching { videos.resolvePathToken(token) }.getOrNull() ?: continue
            if (path.isNotBlank() && File(path).isFile && File(path).length() > 0) return path
        }
        for (token in candidates) {
            val info = runCatching { videos.resolveDownloadInfo(token) }.getOrNull() ?: continue
            if (info.cdnUrl.isNullOrBlank() || info.aesKey.isNullOrBlank()) continue
            val dir = File(context.hostContext().cacheDir, "video_voice_input").apply { mkdirs() }
            dir.listFiles()?.filter { it.isFile && System.currentTimeMillis() - it.lastModified() > 86400000L }?.forEach { it.delete() }
            val target = File(dir, java.util.UUID.randomUUID().toString() + ".mp4")
            val latch = CountDownLatch(1)
            val ok = java.util.concurrent.atomic.AtomicBoolean(false)
            val cb = object : WeChatVideoApi.DownloadCallback {
                override fun onSuccess(file: File?) { ok.set(file == target && target.length() > 0); latch.countDown() }
                override fun onError(message: String?) { latch.countDown() }
            }
            if (videos.downloadCdn(info.md5, info.cdnUrl, info.aesKey, target.absolutePath, cb) &&
                latch.await(20, TimeUnit.SECONDS) && ok.get()) return target.absolutePath
            target.delete()
            break
        }
        return ""
    }
    private fun toast(activity: Activity?, text: String) {
        toastMain(activity, text)
    }

    private fun toastMain(activity: Activity?, text: String) {
        main.post {
            val target = activity ?: (WeChatApis.currentActivity()?.currentActivity() as? Activity)
            if (target != null && !target.isFinishing && !target.isDestroyed) {
                Toast.makeText(target, text, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun findActivity(context: Context?): Activity? {
        var current = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return current as? Activity
    }

    private fun addIconMenuItem(
        menu: Any,
        view: View,
        groupId: Int,
        itemId: Int,
        title: String
    ): MenuItem? {
        findMenuItem(menu, itemId)?.let { return it }
        val iconRes = menuIconResId(view)
        if (iconRes != 0) {
            val iconMethod = KavaReflector.declaredMethods(menu.javaClass).firstOrNull { method ->
                val types = method.parameterTypes
                method.name == "c" &&
                    types.size == 5 &&
                    types[0] == Integer.TYPE &&
                    types[1] == Integer.TYPE &&
                    types[2] == Integer.TYPE &&
                    types[3].isAssignableFrom(String::class.java) &&
                    types[4] == Integer.TYPE
            }
            if (KavaReflector.invokeSuccessfully(iconMethod, menu, groupId, itemId, 0, title, iconRes)) {
                return findMenuItem(menu, itemId)
            }
        }
        val added = KavaReflector.invokeMethod(menu, "add", groupId, itemId, 0, title)
            ?: KavaReflector.invokeMethod(menu, "add", groupId, itemId, 0, title as CharSequence)
        if (added is MenuItem) {
            if (iconRes != 0) runCatching { added.setIcon(iconRes) }
            return added
        }
        if (added != null) return findMenuItem(menu, itemId)
        val fallback = KavaReflector.invokeMethod(menu, "f", itemId, title)
            ?: KavaReflector.invokeMethod(menu, "f", itemId, title as CharSequence)
        return (fallback as? MenuItem) ?: findMenuItem(menu, itemId)
    }

    private fun menuIconResId(view: View?): Int {
        val iconContext = view?.context ?: WeChatApis.currentActivity()?.currentActivity() ?: return 0
        val resources = iconContext.resources
        val packageName = iconContext.packageName
        val candidates = arrayOf(
            "icons_filled_note_voiceinput",
            "icons_filled_finder_record_music",
            "icons_filled_grouptool",
            "icons_filled_share"
        )
        for (name in candidates) {
            for (type in arrayOf("raw", "drawable")) {
                val id = resources.getIdentifier(name, type, packageName)
                if (id != 0) return id
            }
        }
        return 0
    }

    private fun findMenuItem(menu: Any, itemId: Int): MenuItem? =
        KavaReflector.invokeMethod(menu, "findItem", itemId) as? MenuItem

    private fun readMenuGroupId(menu: Any): Int {
        val size = (KavaReflector.invokeMethod(menu, "size") as? Number)?.toInt() ?: 0
        for (index in 0 until size) {
            val item = KavaReflector.invokeMethod(menu, "getItem", index) as? MenuItem ?: continue
            return item.groupId
        }
        return 0
    }

    private fun addTextMenuItem(menu: Any, groupId: Int, itemId: Int, title: String): MenuItem? {
        val added = KavaReflector.invokeMethod(menu, "add", groupId, itemId, 0, title)
            ?: KavaReflector.invokeMethod(menu, "add", groupId, itemId, 0, title as CharSequence)
        if (added is MenuItem) return added
        if (added != null) return findMenuItem(menu, itemId)
        val fallback = KavaReflector.invokeMethod(menu, "f", itemId, title)
            ?: KavaReflector.invokeMethod(menu, "f", itemId, title as CharSequence)
        return (fallback as? MenuItem) ?: findMenuItem(menu, itemId)
    }

    private fun resolveNativeMessage(source: Any?): Any? {
        val tag = if (source is View) source.tag else source ?: return null
        if (isNativeMessageClass(tag.javaClass) && messageId(tag) > 0L) return tag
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

    private fun isNativeMessageClass(clazz: Class<*>): Boolean =
        clazz.name.startsWith("com.tencent.mm.storage.")

    private fun nativeMessageType(message: Any): Int? {
        val type = (KavaReflector.invokeMethod(message, "getType") as? Number)?.toInt()
            ?: (KavaReflector.readField(message, "field_type") as? Number)?.toInt()
            ?: return null
        return WeChatMessageTypes.normalize(type)
    }

    private fun messageId(message: Any): Long {
        val method = KavaReflector.declaredMethods(message.javaClass).firstOrNull { candidate ->
            candidate.parameterTypes.isEmpty() &&
                candidate.name in setOf("getMsgId", "getMsgID", "getId") &&
                (candidate.returnType == java.lang.Long.TYPE || candidate.returnType == java.lang.Long::class.java)
        }
        if (method != null) {
            (KavaReflector.invoke(method, message) as? Number)?.toLong()?.let { return it }
        }
        for (name in arrayOf("field_msgId", "msgId", "msgID")) {
            (KavaReflector.readField(message, name) as? Number)?.toLong()?.let { return it }
        }
        return 0L
    }

    private data class VideoBinding(val nativeMessage: Any, val view: WeakReference<View>)

    companion object {
        const val TAG = "[Hchat:VideoToVoice]"
        private const val MENU_ITEM_ID = 0x7A2001
        private const val MENU_TITLE = "转语音发送"


    }
}
