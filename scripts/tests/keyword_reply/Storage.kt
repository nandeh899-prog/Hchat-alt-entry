package com.aeonlab.toolkit.preferences
import android.content.Context
class Prefs { val counts=java.util.concurrent.ConcurrentHashMap<String,Int>(); fun getInt(key:String,default:Int)=counts[key]?:default; fun edit()=Editor(); inner class Editor {var key="";var value=0;fun putInt(k:String,v:Int)=apply {key=k;value=v};fun commit():Boolean {counts[key]=value;return true}}; var enabled = false; fun getBoolean(key: String, fallback: Boolean) = enabled }
object AeonLabStorage { fun storageDir(context: Context) = java.io.File(context.filesDir, "AeonLab").apply { mkdirs() }; val prefs = Prefs(); fun preferences(context: Context, name: String) = prefs }
