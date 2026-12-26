package com.aeonlab.toolkit.hooks.items.videotovoice

import android.content.Context
import android.content.SharedPreferences
import com.aeonlab.toolkit.preferences.AeonLabStorage

object VideoToVoiceSettings {
    const val PREFS_NAME = "Hchat_video_to_voice_config"
    const val KEY_ENABLE = "enable"
    const val DEFAULT_ENABLE = false

    fun preferences(context: Context): SharedPreferences =
        AeonLabStorage.preferences(context, PREFS_NAME)

    fun enabled(context: Context): Boolean =
        preferences(context).getBoolean(KEY_ENABLE, DEFAULT_ENABLE)
}
