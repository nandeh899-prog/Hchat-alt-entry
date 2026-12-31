package com.aeonlab.toolkit.hooks.items.secretfriend

import com.aeonlab.toolkit.utils.KavaReflector
import com.aeonlab.toolkit.xposed.compat.XC_MethodHook

/** 8.0.49 (2600): setLikedHeader. Only project the UI argument, never edit SnsObject. */
internal object SecretFriendDetailLikes {
    fun install(cl: ClassLoader) {
        val owner = SecretFriendHooks.loadClass(cl, "com.tencent.mm.plugin.sns.ui.SnsCommentDetailUI")
            ?: error("详情页类缺失")
        val node = SecretFriendHooks.loadClass(cl, "f64.ya5") ?: error("点赞节点缺失")
        val user = KavaReflector.declaredFields(node).singleOrNull {
            !KavaReflector.isStatic(it) && it.name == "d" && it.type == String::class.java
        } ?: error("点赞账号字段不匹配")
        user.isAccessible = true
        val method = KavaReflector.declaredMethods(owner).singleOrNull {
            !KavaReflector.isStatic(it) && it.name == "p7" && it.returnType == Boolean::class.javaPrimitiveType &&
                it.parameterCount == 2 && it.parameterTypes[0] == List::class.java &&
                it.parameterTypes[1] == Boolean::class.javaPrimitiveType
        } ?: error("点赞展示方法不匹配")
        check(SecretFriendHooks.hook(method, object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                if (!SecretFriendState.active() || !SecretFriendState.surfaceOn(SecretFriendState.Surface.MOMENTS)) return
                val source = param.args.getOrNull(0) as? List<*> ?: return
                val hidden = SecretFriendState.hidden()
                if (source.isEmpty() || hidden.isEmpty()) return
                val kept = source.filterNot { item ->
                    node.isInstance(item) && (KavaReflector.readField(user, item) as? String)?.let { it in hidden } == true
                }
                if (kept.size != source.size) param.args[0] = kept
            }
        })) { "详情点赞展示挂载失败" }
    }
}
