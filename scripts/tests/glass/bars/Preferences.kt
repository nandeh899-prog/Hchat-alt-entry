package android.content
class SharedPreferences {
    fun interface OnSharedPreferenceChangeListener { fun change(p:SharedPreferences,key:String?) }
    val listeners = mutableListOf<OnSharedPreferenceChangeListener>()
    val flags = mutableMapOf<String,Boolean>()
    fun registerOnSharedPreferenceChangeListener(l:OnSharedPreferenceChangeListener) { listeners.add(l) }
    fun unregisterOnSharedPreferenceChangeListener(l:OnSharedPreferenceChangeListener) { listeners.remove(l) }
    fun getBoolean(k:String,d:Boolean) = flags[k] ?: d
    operator fun set(k:String,v:Boolean) { flags[k]=v; listeners.toList().forEach { it.change(this,k) } }
}
