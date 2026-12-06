package android.content

open class Context {
    val packageName: String = "com.tencent.mm"
    val resources: Resources = Resources()
}
class Resources {
    var identifierLookups = 0
        private set
    fun getIdentifier(name: String, type: String, packageName: String): Int {
        identifierLookups++
        if (type != "id") return 0
        if (packageName == "android" && name == "text1") return 1004
        if (packageName != "com.tencent.mm") return 0
        return when (name) { "ei" -> 1001; "jlt" -> 1002; "cg7" -> 1006; "wk" -> 1003; "wn" -> 1005; else -> 0 }
    }
}
interface SharedPreferences {
    fun interface OnSharedPreferenceChangeListener {
        fun onSharedPreferenceChanged(preferences: SharedPreferences, key: String?)
    }
    fun registerOnSharedPreferenceChangeListener(listener: OnSharedPreferenceChangeListener)
}
