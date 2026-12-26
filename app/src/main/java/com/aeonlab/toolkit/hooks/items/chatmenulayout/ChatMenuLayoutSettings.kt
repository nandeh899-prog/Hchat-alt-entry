package com.aeonlab.toolkit.hooks.items.chatmenulayout

import android.content.Context
import android.content.SharedPreferences
import com.aeonlab.toolkit.preferences.AeonLabStorage

object ChatMenuLayoutSettings {
    const val PREFS_NAME = "Hchat_chat_menu_layout_config"
    const val KEY_ENABLE = "enable"
    const val KEY_ROWS = "rows"
    const val KEY_COLUMNS = "columns"
    const val KEY_SCALE = "scale"

    const val DEFAULT_ENABLE = false
    const val DEFAULT_ROWS = 3
    const val DEFAULT_COLUMNS = 7
    const val DEFAULT_SCALE = 90
    const val MIN_ROWS = 1
    const val MAX_ROWS = 6
    const val MIN_COLUMNS = 2
    const val MAX_COLUMNS = 9
    const val MIN_SCALE = 50
    const val MAX_SCALE = 150

    fun preferences(context: Context): SharedPreferences =
        AeonLabStorage.preferences(context, PREFS_NAME)

    fun isEnabled(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(KEY_ENABLE, DEFAULT_ENABLE)

    fun rows(prefs: SharedPreferences): Int =
        prefs.getInt(KEY_ROWS, DEFAULT_ROWS).coerceIn(MIN_ROWS, MAX_ROWS)

    fun columns(prefs: SharedPreferences): Int =
        prefs.getInt(KEY_COLUMNS, DEFAULT_COLUMNS).coerceIn(MIN_COLUMNS, MAX_COLUMNS)

    fun scale(prefs: SharedPreferences): Int =
        prefs.getInt(KEY_SCALE, DEFAULT_SCALE).coerceIn(MIN_SCALE, MAX_SCALE)

    fun reset(prefs: SharedPreferences) {
        prefs.edit()
            .putInt(KEY_ROWS, DEFAULT_ROWS)
            .putInt(KEY_COLUMNS, DEFAULT_COLUMNS)
            .putInt(KEY_SCALE, DEFAULT_SCALE)
            .apply()
    }
}
