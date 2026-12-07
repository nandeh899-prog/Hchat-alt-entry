package com.aeonlab.toolkit.xposed.compat
object CompatRuntime {
 var apk: String? = null
 fun moduleApkPath(): String? = apk
}
