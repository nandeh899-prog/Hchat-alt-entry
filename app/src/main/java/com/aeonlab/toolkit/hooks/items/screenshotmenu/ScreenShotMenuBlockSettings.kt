package com.aeonlab.toolkit.hooks.items.screenshotmenu

import android.content.Context
import android.content.SharedPreferences
import com.aeonlab.toolkit.preferences.AeonLabStorage

object ScreenShotMenuBlockSettings {
    const val PREFS_NAME = "Hchat_screenshot_menu_block"
    const val KEY_ENABLE = "screenshot_menu_block_enable"
    const val DEFAULT_ENABLE = true

    fun preferences(context: Context): SharedPreferences =
        AeonLabStorage.preferences(context.applicationContext ?: context, PREFS_NAME)
}
