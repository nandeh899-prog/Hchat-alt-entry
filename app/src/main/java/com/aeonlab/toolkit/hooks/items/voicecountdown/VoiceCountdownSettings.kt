package com.aeonlab.toolkit.hooks.items.voicecountdown

import android.content.Context
import com.aeonlab.toolkit.preferences.AeonLabStorage

internal object VoiceCountdownSettings {
    const val PREFS_NAME = "Hchat_voice_countdown"
    const val KEY_ENABLE = "enabled"

    fun enabled(context: Context): Boolean =
        AeonLabStorage.preferences(context, PREFS_NAME).getBoolean(KEY_ENABLE, false)

    fun setEnabled(context: Context, enabled: Boolean): Boolean =
        AeonLabStorage.preferences(context, PREFS_NAME).edit().putBoolean(KEY_ENABLE, enabled).commit()
}
