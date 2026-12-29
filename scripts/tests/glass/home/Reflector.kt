package com.aeonlab.toolkit.utils
object KavaReflector {
    fun loadClass(name:String, loader:ClassLoader):Class<*>? = android.app.Activity::class.java
    fun findMethodRecursive(c:Class<*>, name:String, vararg args:Class<*>):String? = name
}
