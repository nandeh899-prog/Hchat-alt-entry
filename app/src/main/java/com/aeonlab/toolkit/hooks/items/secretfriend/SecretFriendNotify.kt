package com.aeonlab.toolkit.hooks.items.secretfriend

import com.aeonlab.toolkit.xposed.compat.XC_MethodHook
import com.aeonlab.toolkit.utils.HLog
import com.aeonlab.toolkit.utils.KavaReflector
import java.util.concurrent.atomic.AtomicBoolean

/** 本地会话通知静音。微信 8.0.49 (2600) 的普通通知和 LightPush 均以参数 1 作为 Main_User。 */
object SecretFriendNotify {
    private const val PREFIX = "com.tencent.mm.booter.notification."
    private const val TAG = "[AeonLab:secret_friend]"

    fun install(cl: ClassLoader, version: Int, push: Boolean): String {
        val legacy = version == 2600
        val process = if (push) "push" else "main"
        fun bind(light: Boolean): Boolean = runCatching {
            val suffix = if (light) (if (legacy) "w" else "e0") else (if (legacy) "q" else "x")
            val owner = SecretFriendHooks.loadClass(cl, PREFIX + suffix) ?: return@runCatching false
            val method = KavaReflector.declaredMethods(owner).singleOrNull { m ->
                val t = m.parameterTypes
                m.returnType == Void.TYPE && if (light) {
                    !KavaReflector.isStatic(m) && t.size == 7 && t[0] == Long::class.javaPrimitiveType &&
                        (1..4).all { t[it] == String::class.java } && Map::class.java.isAssignableFrom(t[5]) &&
                        (!legacy || (m.name == "g" && t[6].name == "f64.x3"))
                } else {
                    KavaReflector.isStatic(m) && t.size == 6 && t[0] == owner &&
                        t[1] == String::class.java && t[2] == String::class.java &&
                        t[3] == Int::class.javaPrimitiveType && t[4] == Int::class.javaPrimitiveType &&
                        t[5] == Boolean::class.javaPrimitiveType && (!legacy || m.name == "d")
                }
            } ?: return@runCatching false
            val route = if (light) "light" else "normal"
            val logged = AtomicBoolean()
            SecretFriendHooks.hook(method, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    val talker = param.args.getOrNull(1) as? String ?: return
                    if (talker.isBlank()) return
                    val muted = runCatching {
                        SecretFriendState.surfaceOn(SecretFriendState.Surface.NOTIFY) &&
                            !SecretFriendState.isTemporarilyShown() && talker in SecretFriendState.hidden()
                    }.getOrDefault(false)
                    if (!muted) return
                    param.result = null
                    if (logged.compareAndSet(false, true)) runCatching {
                        HLog.i("$TAG 消息通知首次静音 process=$process route=$route")
                    }
                }
            })
        }.getOrDefault(false)

        val normal = bind(false)
        val light = bind(true)
        val status = "process=$process normal=$normal light=$light"
        check(normal || light) { "消息通知两个入口均未挂载 $status" }
        runCatching { HLog.i("$TAG 消息通知挂载结果 $status") }
        return status
    }
}
