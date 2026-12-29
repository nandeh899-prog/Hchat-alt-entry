package com.aeonlab.toolkit.hooks.core
import com.aeonlab.toolkit.xposed.compat.XC_MethodHook
object HookRegistry {
    fun get() = this
    val callbacks = mutableMapOf<String,XC_MethodHook>()
    fun hook(name:String, cb:XC_MethodHook):XC_MethodHook.Unhook {
        check(callbacks.put(name,cb) == null)
        return XC_MethodHook.Unhook(name)
    }
    fun unhook(token:XC_MethodHook.Unhook) { check(callbacks.remove(token.name) != null) }
    fun fire(name:String, obj:Any, vararg args:Any) {
        val p = XC_MethodHook.MethodHookParam(obj,args)
        val cb = callbacks.getValue(name)
        cb.beforeHookedMethod(p)
        cb.afterHookedMethod(p)
    }
}
