package com.aeonlab.toolkit.xposed.compat
open class XC_MethodHook {
    class Unhook(val name:String)
    class MethodHookParam(val thisObject:Any,val args:Array<out Any>) {
        fun hasThrowable() = false
    }
    open fun beforeHookedMethod(param:MethodHookParam) {}
    open fun afterHookedMethod(param:MethodHookParam) {}
}
