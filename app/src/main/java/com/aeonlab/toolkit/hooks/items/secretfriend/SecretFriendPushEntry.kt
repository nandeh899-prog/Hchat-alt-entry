package com.aeonlab.toolkit.hooks.items.secretfriend

import android.app.Application
import com.aeonlab.toolkit.xposed.compat.XC_MethodHook
import com.aeonlab.toolkit.utils.KavaReflector
import com.aeonlab.toolkit.xposed.compat.XC_LoadPackage
import com.aeonlab.toolkit.hooks.core.HookRegistry

/**
 * :push 进程的轻量入口。Hchat 的普通 Feature 只在主进程加载，但密友的
 * 消息通知抑制必须同时挂在 :push 进程；这里只安装这一个最小通道。
 */
object SecretFriendPushEntry {
    private const val TAG = "[AeonLab:secret_friend:push]"

    @JvmStatic
    fun install(lpparam: XC_LoadPackage.LoadPackageParam) {
        val process = lpparam.processName ?: return
        if (process != "com.tencent.mm:push") return
        val classLoader = lpparam.classLoader ?: return
        runCatching {
            val onCreate = KavaReflector.findMethodRecursive(Application::class.java, "onCreate")
                ?: error("Application.onCreate not found")
            HookRegistry.get().hook(
                    onCreate,
                    object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam) {
                            val app = param.thisObject as? Application ?: return
                            runCatching {
                                SecretFriendRuntime.init(app)
                                SecretFriendNotify.install(classLoader, runCatching { app.packageManager.getPackageInfo("com.tencent.mm", 0).versionCode }.getOrDefault(-1), push = true)
                            }.onFailure {
                                SecretFriendLog.e("$TAG 通知抑制安装失败", it)
                            }
                        }
                    }
            )
        }.onFailure {
            SecretFriendLog.e("$TAG Application Hook 安装失败", it)
        }
    }
}
