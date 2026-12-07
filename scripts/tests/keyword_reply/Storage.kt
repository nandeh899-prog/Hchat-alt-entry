package com.aeonlab.toolkit.preferences
import android.content.Context
class Prefs { var enabled = false; fun getBoolean(key: String, fallback: Boolean) = enabled }
object AeonLabStorage { val prefs = Prefs(); fun preferences(context: Context, name: String) = prefs }
