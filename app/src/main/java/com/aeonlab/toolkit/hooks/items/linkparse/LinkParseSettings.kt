package com.aeonlab.toolkit.hooks.items.linkparse

import android.content.Context
import com.aeonlab.toolkit.preferences.AeonLabStorage
import org.json.JSONArray

internal class LinkParseSettings(context: Context) {
    private val prefs = AeonLabStorage.preferences(context, PREFS_NAME)

    fun enabled() = prefs.getBoolean(KEY_ENABLE, false)

    fun useKit9() = prefs.getBoolean(KEY_KIT9, false)
    fun useGy() = prefs.getBoolean(KEY_GY, false)
    fun enabled(platform: WorkLinkMatcher.Platform) = when (platform) {
        WorkLinkMatcher.Platform.EXTERNAL -> useKit9() || useGy()
        else -> prefs.getBoolean(
            if (platform == WorkLinkMatcher.Platform.DOUYIN) KEY_DOUYIN else KEY_XHS, false
        )
    }

    fun mediaRules() = LinkParseMediaRules(
        video = prefs.getBoolean(KEY_AUTO_VIDEO, true),
        audio = prefs.getBoolean(KEY_AUTO_AUDIO, false),
        gallery = prefs.getBoolean(KEY_AUTO_GALLERY, true),
        manualVideo = prefs.getBoolean(KEY_MENU_VIDEO, false),
        manualAudio = prefs.getBoolean(KEY_MENU_AUDIO, false)
    )
    fun permitsManual(platform: WorkLinkMatcher.Platform, action: LinkParseAction): Boolean =
        enabled() && enabled(platform) && mediaRules().permitsManual(action)
    fun allowedTalkers(): Set<String> = runCatching {
        val array = JSONArray(prefs.getString(KEY_ALLOWED_TALKERS, "[]").orEmpty())
        buildSet {
            for (index in 0 until array.length()) {
                array.optString(index).trim().takeIf(String::isNotEmpty)?.let(::add)
            }
        }
    }.getOrDefault(emptySet())

    fun saveAllowedTalkers(values: Set<String>) {
        val array = JSONArray()
        values.map { it.trim() }.filter(String::isNotEmpty).distinct().forEach { array.put(it) }
        prefs.edit().putString(KEY_ALLOWED_TALKERS, array.toString()).commit()
    }

    fun groupAtMeOnly() = prefs.getBoolean(KEY_GROUP_AT_ME_ONLY, false)

    fun allows(
        platform: WorkLinkMatcher.Platform,
        talker: String,
        group: Boolean,
        outgoing: Boolean,
        atMe: Boolean
    ): Boolean {
        if (!enabled() || !enabled(platform)) return false
        if (outgoing) return true
        if (talker.isBlank() || talker !in allowedTalkers()) return false
        return !group || !groupAtMeOnly() || atMe
    }

    companion object {
        const val PREFS_NAME = "Hchat_link_parse_config"
        const val KEY_AUTO_VIDEO = "auto_video"
        const val KEY_AUTO_AUDIO = "auto_audio"
        const val KEY_AUTO_GALLERY = "auto_gallery"
        const val KEY_MENU_VIDEO = "menu_video"
        const val KEY_MENU_AUDIO = "menu_audio"
        const val KEY_KIT9 = "external_kit9"
        const val KEY_GY = "external_gy"
        const val KEY_ENABLE = "enable"
        const val KEY_DOUYIN = "douyin"
        const val KEY_XHS = "xiaohongshu"
        const val KEY_ALLOWED_TALKERS = "allowed_talkers"
        const val KEY_GROUP_AT_ME_ONLY = "group_at_me_only"
    }
}
