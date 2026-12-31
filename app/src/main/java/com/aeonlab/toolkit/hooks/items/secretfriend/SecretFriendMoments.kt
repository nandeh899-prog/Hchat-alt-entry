package com.aeonlab.toolkit.hooks.items.secretfriend

import com.aeonlab.toolkit.hooks.items.secretfriend.SecretFriendHostNames
import com.aeonlab.toolkit.hooks.items.secretfriend.SecretFriendState
import com.aeonlab.toolkit.xposed.compat.XC_MethodHook
import com.aeonlab.toolkit.utils.KavaReflector
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.util.Collections
import java.util.IdentityHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * 密友的 L1.7：**朋友圈信息流（MVVM 版）** 的内存层过滤。
 *
 * 为什么 SQL 改写不够：
 *  8.0.79 的「improve」时间线（`com.tencent.mm.plugin.sns.ui.improve.ImproveSnsTimelineUI`）
 *  渲染的是 `MvvmList` 里的内存快照，SQL 那条 `SnsInfo … NOT IN (…)` 改写只影响「回表」，
 *  时间线页面仍会把人已经加载进内存的动态画出来（真机实测：SQL 改写日志命中，UI 上人还在）。
 *
 * 8.0.79 的实际数据链（静态 + 运行时探针核实）：
 *  - 时间线 adapter = `com.tencent.mm.plugin.sns.ui.improve.component.h2`；
 *  - 数据在父类 `vt3.y1.I: com.tencent.mm.plugin.mvvmlist.MvvmList`（运行时就是基类本身）；
 *  - `MvvmList#g(List)`（handleSnapshotList）把快照映射成条目列表，条目是 `fl4.b`；
 *  - `fl4.b.d: dl4.p`，而 `dl4.p` 的父类 `im.t6` 有 `getUserName()` → 作者 wxid。
 *
 * 所以在这里 hook `MvvmList#g` 的 after，把作者在名单里的条目剔掉。
 * 只处理 `dl4.p` 条目（时间线专属），不会影响会话/通讯录等其它 MvvmList 使用者。
 */
object SecretFriendMoments {

    private const val TAG = "sf-moments"

    private val filtered = AtomicInteger(0)

    @Volatile
    private var snsModelClass: Class<*>? = null

    @Volatile
    private var getUserNameMethod: Method? = null

    @Volatile
    private var timelineField: Field? = null

    private val probeSeen = Collections.synchronizedSet(
        Collections.newSetFromMap(IdentityHashMap<Class<*>, Boolean>()),
    )

    fun install(cl: ClassLoader): String {
        val mvvmList = SecretFriendHooks.loadClass(cl, "com.tencent.mm.plugin.mvvmlist.MvvmList")
            ?: throw IllegalStateException("MvvmList 未找到")
        // 按版本配对校验，避免跨版本拼接同名类。8.0.49：vh3.a.d → th3.p → zi.e6。
        val pairs = SecretFriendHostNames.SNS_ITEM.zip(SecretFriendHostNames.SNS_MODEL) +
            listOf("vh3.a" to "th3.p")
        val matches = pairs.mapNotNull { (itemName, modelName) ->
            val item = SecretFriendHooks.loadClass(cl, itemName) ?: return@mapNotNull null
            val model = SecretFriendHooks.loadClass(cl, modelName) ?: return@mapNotNull null
            val field = KavaReflector.declaredFields(item).singleOrNull {
                !KavaReflector.isStatic(it) && it.type == model
            } ?: return@mapNotNull null
            val getter = KavaReflector.findMethodRecursive(model, "getUserName")
                ?: return@mapNotNull null
            if (KavaReflector.isStatic(getter) || getter.returnType != String::class.java) return@mapNotNull null
            Triple(item, field, getter)
        }
        val (itemCls, field, getter) = matches.singleOrNull()
            ?: throw IllegalStateException("朋友圈条目与作者模型匹配数量异常：${matches.size}")
        val snsModel = field.type
        field.isAccessible = true
        timelineField = field
        snsModelClass = snsModel
        getUserNameMethod = getter
        // projection: `(List) -> List`（81 `h` / 79 `g`；方法名每版都变，只认签名）
        val g = KavaReflector.declaredMethods(mvvmList).singleOrNull {
            !KavaReflector.isStatic(it) &&
            it.parameterCount == 1 &&
                List::class.java.isAssignableFrom(it.parameterTypes[0]) &&
                List::class.java.isAssignableFrom(it.returnType)
        } ?: throw IllegalStateException("MvvmList#(List)List 未找到")
        if (!SecretFriendHooks.hook(g, filterHook)) throw IllegalStateException("hook MvvmList#${g.name} 失败")

        installAdapterProbe(cl)
        SecretFriendLog.i("$TAG: 时间线内存过滤已挂 MvvmList#${g.name}（条目 ${itemCls.simpleName} → ${snsModel.simpleName}）")
        return "时间线 MvvmList 过滤"
    }

    private val filterHook = object : XC_MethodHook() {
        override fun afterHookedMethod(param: MethodHookParam) {
            try {
                if (!SecretFriendState.active()) return
                if (!SecretFriendState.surfaceOn(SecretFriendState.Surface.MOMENTS)) return
                @Suppress("UNCHECKED_CAST")
                val list = param.result as? List<Any?> ?: return
                if (list.isEmpty()) return
                val hidden = SecretFriendState.hidden()
                if (hidden.isEmpty()) return
                val kept = ArrayList<Any?>(list.size)
                var removed = 0
                for (it in list) {
                    val author = authorOf(it)
                    if (author != null && author in hidden) {
                        removed++
                        continue
                    }
                    kept += it
                }
                if (removed == 0) return
                param.result = kept
                if (filtered.addAndGet(removed) <= 20) {
                    SecretFriendLog.i("$TAG: 时间线已过滤 $removed 条（${list.size} → ${kept.size}）")
                }
            } catch (t: Throwable) {
                SecretFriendLog.e("$TAG: 时间线过滤异常（已忽略）", t)
            }
        }
    }

    private fun authorOf(item: Any?): String? {
        if (item == null) return null
        val modelCls = snsModelClass ?: return null
        val field = timelineField ?: return null
        val model = when {
            modelCls.isInstance(item) -> item
            field.declaringClass.isInstance(item) -> field.get(item)
            else -> null
        } ?: return null
        return KavaReflector.invoke(getUserNameMethod, model) as? String
    }
    /** 调试：adapter 类/字段快照（仅在「调试：打印 SQL 形状」打开时打，用来核对锚点有没有漂） */
    private fun installAdapterProbe(cl: ClassLoader) {
        runCatching {
            val rv = SecretFriendHooks.loadClass(cl, "androidx.recyclerview.widget.RecyclerView") ?: return
            val setAdapter = rv.declaredMethods.firstOrNull { it.name == "setAdapter" && it.parameterCount == 1 } ?: return
            SecretFriendHooks.hook(setAdapter, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    runCatching {
                        if (!SecretFriendPrefs.getBool(SecretFriendKeys.SF_DEBUG_SQL, false)) return
                        val adapter = param.args.getOrNull(0) ?: return
                        val cls = adapter.javaClass
                        if (!probeSeen.add(cls)) return
                        SecretFriendLog.i("$TAG: adapter=${cls.name}")
                    }.onFailure { SecretFriendLog.w("$TAG: adapter 探针异常 ${it.message}") }
                }
            })
        }.onFailure { SecretFriendLog.w("$TAG: adapter 探针挂载失败 ${it.message}") }
    }
}
