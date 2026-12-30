package com.aeonlab.toolkit.hooks.items.secretfriend

import com.aeonlab.toolkit.hooks.items.secretfriend.SecretFriendHostNames
import com.aeonlab.toolkit.hooks.items.secretfriend.SecretFriendState
import com.aeonlab.toolkit.xposed.compat.XC_MethodHook
import android.os.Handler
import android.os.Looper
import com.aeonlab.toolkit.utils.KavaReflector
import java.lang.reflect.Method
import java.util.WeakHashMap
import java.lang.reflect.Field
import java.util.concurrent.atomic.AtomicInteger

/**
 * 密友的 L1.6：**通讯录列表（MVVM 版）** 的内存层过滤。
 *
 * 为什么 SQL 改写管不了通讯录：
 *  8.0.79 的通讯录 tab 是 `com.tencent.mm.ui.contact.address.MvvmAddressUIFragment` +
 *  `AddressLiveList`（`MvvmList` 子类）。列表内容来自 `ContactStorage` 的**内存缓存**，
 *  只有轮询/重建时才回表；查询期注入 `rcontact.username NOT IN (...)` 之后，页面仍然渲染
 *  （实测：SQL 改写日志每页都命中，UI 上人还在）。真正决定显示内容的是
 *  `AddressLiveList#g(List)List` 这个 projection：它把快照 List 映射成 `dp5.g` 条目列表。
 *
 * 做法：after 里把结果里的「联系人条目」按 `dp5.g.d`（= `com.tencent.mm.storage.y3`）
 * 的 `field_username` 过滤掉名单内的人。条目类型（`dp5.g.e`）为 0/1 的是分组头/占位，
 * 没有 contact 字段，原样保留。
 *
 * 锚点全部用反射形状找，不写混淆方法名以外的东西：
 *  - `AddressLiveList#g(List)List`
 *  - `dp5.g#d: y3`（字段名可能漂，按「类型是 com.tencent.mm.storage.y3 的字段」找）
 *  - `y3` 的父类 `im.f2` 里有 `field_username`（`im.f2#Z0()` 就是读它，证实名字未混淆）
 */
object SecretFriendContacts {

    private const val TAG = "sf-contacts"

    private val filtered = AtomicInteger(0)
    private val liveLists = WeakHashMap<Any, Boolean>()
    private val main = Handler(Looper.getMainLooper())
    @Volatile
    private var refreshMethod: Method? = null

    /** Only invoke the refresh entry verified in the installed 8.0.49 bytecode. */
    fun refresh() {
        val method = refreshMethod ?: return
        val targets = synchronized(liveLists) { liveLists.keys.toList() }
        if (targets.isEmpty()) return
        main.post {
            for (target in targets) {
                runCatching { KavaReflector.invoke(method, target) }
                    .onFailure { SecretFriendLog.w("$TAG: 通讯录重新加载失败") }
            }
        }
    }

    @Volatile
    private var contactField: Field? = null

    @Volatile
    private var usernameField: Field? = null

    fun install(cl: ClassLoader): String {
        val live = SecretFriendHooks.loadClass(cl, "com.tencent.mm.ui.contact.address.AddressLiveList")
            ?: throw IllegalStateException("AddressLiveList 未找到")
        // 条目类：dex 里就是顶层包 dp5 的 g（列表 projection 的 check-cast 目标）
        val item = SecretFriendHooks.loadClass(cl, *SecretFriendHostNames.CONTACT_ROW)
            ?: throw IllegalStateException("通讯录条目类 dp5.g 未找到")
        // 多个版本的候选类可能同时存在；必须以实际条目字段为准，
        // 不能独立取首个可加载的联系人模型（8.0.49 同时包含 a4/y3/k4）。
        val candidates = item.declaredFields.filter {
            it.type.name in SecretFriendHostNames.CONTACT &&
                findField(it.type, "field_username")?.type == String::class.java
        }
        val selected = candidates.singleOrNull()
            ?: throw IllegalStateException("${item.name} 联系人字段匹配不唯一或未找到：${candidates.size}")
        val contact = selected.type
        val selectedUsername = findField(contact, "field_username")
            ?: throw IllegalStateException("${contact.name} 里没有 field_username")
        contactField = selected.apply { isAccessible = true }
        usernameField = selectedUsername

        // projection: `(List) -> List`（81 `h` / 79 `g`；方法名每版都变，只认签名）
        val m = live.declaredMethods.firstOrNull {
            it.parameterCount == 1 &&
                List::class.java.isAssignableFrom(it.parameterTypes[0]) &&
                List::class.java.isAssignableFrom(it.returnType)
        } ?: throw IllegalStateException("AddressLiveList#(List)List 未找到")
        refreshMethod = if (item.name == "kd4.g" && contact.name == "com.tencent.mm.storage.k4" && m.name == "d") {
            live.superclass?.declaredMethods?.firstOrNull {
                it.name == "o" && it.parameterCount == 0 && it.returnType == Void.TYPE
            }?.apply { isAccessible = true }
        } else null
        if (!SecretFriendHooks.hook(m, hook)) throw IllegalStateException("hook AddressLiveList#${m.name} 失败")
        SecretFriendLog.i("$TAG: 通讯录 MVVM 过滤已挂 ${live.simpleName}#${m.name}")
        return "通讯录 LiveList 过滤"
    }

    private fun findField(cls: Class<*>, name: String): Field? {
        var c: Class<*>? = cls
        while (c != null && c != Any::class.java) {
            c.declaredFields.firstOrNull { it.name == name }?.let {
                it.isAccessible = true
                return it
            }
            c = c.superclass
        }
        return null
    }

    private val hook = object : XC_MethodHook() {
        override fun afterHookedMethod(param: MethodHookParam) {
            try {
                param.thisObject?.let { target ->
                    synchronized(liveLists) { liveLists[target] = true }
                }
                if (!SecretFriendState.active()) return
                if (!SecretFriendState.surfaceOn(SecretFriendState.Surface.CONTACTS)) return
                @Suppress("UNCHECKED_CAST")
                val list = param.result as? List<Any?> ?: return
                if (list.isEmpty()) return
                val hidden = SecretFriendState.hidden()
                if (hidden.isEmpty()) return
                val cf = contactField ?: return
                val uf = usernameField ?: return
                val kept = ArrayList<Any?>(list.size)
                var removed = 0
                for (it in list) {
                    val contact = if (it == null) null else runCatching { cf.get(it) }.getOrNull()
                    val name = if (contact == null) null else runCatching { uf.get(contact) as? String }.getOrNull()
                    if (name != null && name in hidden) {
                        removed++
                        continue
                    }
                    kept += it
                }
                if (removed == 0) return
                param.result = kept
                if (filtered.addAndGet(removed) <= 20) {
                    SecretFriendLog.i("$TAG: 通讯录列表已过滤 $removed 条（总数 ${list.size} → ${kept.size}）")
                }
            } catch (t: Throwable) {
                SecretFriendLog.e("$TAG: 通讯录过滤异常（已忽略）", t)
            }
        }
    }
}
