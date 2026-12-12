package com.aeonlab.toolkit.hooks.items.musicorder

import android.content.Context
import com.aeonlab.toolkit.preferences.AeonLabStorage
import org.json.JSONArray

class QQMusicOrderSettings(context: Context?) {
    private val prefs = context?.let { AeonLabStorage.preferences(it, PREFS_NAME) }

    fun isEnabled(): Boolean = boolean(KEY_ENABLE, DEFAULT_ENABLE)

    fun interceptOwnCommand(): Boolean = boolean(KEY_INTERCEPT_OWN_COMMAND, DEFAULT_INTERCEPT_OWN_COMMAND)

    fun sendAsCard(): Boolean = boolean(KEY_SEND_AS_CARD, DEFAULT_SEND_AS_CARD)

    fun sendAsVoice(): Boolean = boolean(KEY_SEND_AS_VOICE, DEFAULT_SEND_AS_VOICE)

    fun customSingerEnabled(): Boolean = boolean(KEY_CUSTOM_SINGER, DEFAULT_CUSTOM_SINGER)

    fun replaceSingerWithNickname(): Boolean = boolean(KEY_REPLACE_SINGER_WITH_NICKNAME, DEFAULT_REPLACE_SINGER_WITH_NICKNAME)

    fun replaceCoverWithAvatar(): Boolean = boolean(KEY_REPLACE_COVER_WITH_AVATAR, DEFAULT_REPLACE_COVER_WITH_AVATAR)

    fun defaultSinger(): String = string(KEY_DEFAULT_SINGER, DEFAULT_SINGER).trim()

    fun nicknameSuffix(): String = string("music_nickname_suffix", "")
    fun qqUin(): String = MusicSourcePolicy.uin(string("music_qq_uin", ""))
    fun appId(): String = string(KEY_APP_ID, DEFAULT_APP_ID).trim().ifBlank { DEFAULT_APP_ID }

    /** Shared settings override legacy per-bot API settings only after explicit saving. */
    fun musicConfig(legacy: java.util.Properties = java.util.Properties()): java.util.Properties = java.util.Properties().apply {
        putAll(legacy)
        // 共享配置成为唯一音源入口；历史配置仅在尚无共享优先级时迁移。
        val savedPriority = runCatching { prefs?.getString("music_source_priority", null) }.getOrNull()
        if (savedPriority == null && !containsKey("music_source_priority")) {
            val preferred = runCatching { prefs?.getString("music_default_source", null) }.getOrNull()
            setProperty("music_source_priority", (listOfNotNull(preferred) + MusicSourcePolicy.sources).distinct().joinToString(","))
        }
        prefs?.all?.forEach { (key, value) ->
            if (key.startsWith("api_") || key.startsWith("music_")) {
                when (value) {
                    is String -> setProperty(key, value)
                    is Boolean -> setProperty(key, value.toString())
                }
            }
        }
        if (runCatching { prefs?.getString("api_url_qq", "") }.getOrNull().isNullOrBlank()) {
            stringPropertyNames().filter { it.startsWith("api_") && it.endsWith("_qq") }.forEach { remove(it) }
        }
        MusicSourcePolicy.all(this).forEach { source ->
            if (getProperty("music_source_api_default_$source") == "true") {
                stringPropertyNames().filter { it.startsWith("api_") && it.endsWith("_$source") }.forEach { remove(it) }
            }
        }
    }
    private fun splitTriggers(value: String): List<String> = value.split(',', '，', '\n').map(String::trim).filter(String::isNotEmpty).distinct()
    fun cardTriggers(): List<String> = splitTriggers(string(KEY_CARD_TRIGGERS, "")).ifEmpty { triggers() }
    /** 语音触发词独立配置；未配置时只认默认语音指令，不能回退成通用触发词，否则卡片指令会被判成语音。 */
    fun voiceTriggers(): List<String> = splitTriggers(string(KEY_VOICE_TRIGGERS, "")).ifEmpty { listOf(DEFAULT_VOICE_TRIGGERS) }
    fun triggers(): List<String> = splitTriggers(string(KEY_TRIGGERS, DEFAULT_TRIGGERS)).ifEmpty { listOf(DEFAULT_TRIGGERS) }

    fun allowedTalkers(): Set<String> = parseStringSet(string(KEY_ALLOWED_TALKERS, ""))

    fun saveAllowedTalkers(values: Set<String>) {
        prefs?.edit()?.putString(KEY_ALLOWED_TALKERS, encodeStringSet(values))?.commit()
    }

    private fun boolean(key: String, defaultValue: Boolean): Boolean = runCatching {
        prefs?.getBoolean(key, defaultValue) ?: defaultValue
    }.getOrDefault(defaultValue)

    private fun string(key: String, defaultValue: String): String = runCatching {
        prefs?.getString(key, defaultValue) ?: defaultValue
    }.getOrDefault(defaultValue)

    companion object {
        const val PREFS_NAME = "AeonLab_qq_music_order_config"

        const val KEY_ENABLE = "qq_music_order_enable"
        const val KEY_INTERCEPT_OWN_COMMAND = "qq_music_order_intercept_own_command"
        const val KEY_SEND_AS_CARD = "qq_music_order_send_as_card"
        const val KEY_SEND_AS_VOICE = "qq_music_order_send_as_voice"
        const val KEY_CUSTOM_SINGER = "qq_music_order_custom_singer"
        const val KEY_DEFAULT_SINGER = "qq_music_order_default_singer"
        const val KEY_APP_ID = "qq_music_order_app_id"
        const val KEY_TRIGGERS = "qq_music_order_triggers"
        const val KEY_CARD_TRIGGERS = "qq_music_order_card_triggers"
        const val KEY_VOICE_TRIGGERS = "qq_music_order_voice_triggers"
        const val KEY_REPLACE_COVER_WITH_AVATAR = "qq_music_order_replace_cover_with_avatar"
        const val KEY_REPLACE_SINGER_WITH_NICKNAME = "qq_music_order_replace_singer_with_nickname"
        const val KEY_ALLOWED_TALKERS = "qq_music_order_allowed_talkers"

        const val DEFAULT_ENABLE = false
        const val DEFAULT_INTERCEPT_OWN_COMMAND = false
        const val DEFAULT_SEND_AS_CARD = true
        const val DEFAULT_SEND_AS_VOICE = false
        const val DEFAULT_CUSTOM_SINGER = false
        const val DEFAULT_SINGER = ""
        const val DEFAULT_APP_ID = "wx485a97c844086dc9"
        const val DEFAULT_TRIGGERS = "点歌"
        const val DEFAULT_VOICE_TRIGGERS = "语音点歌"
        const val DEFAULT_REPLACE_COVER_WITH_AVATAR = false
        const val DEFAULT_REPLACE_SINGER_WITH_NICKNAME = false

        @JvmStatic
        fun parseStringSet(value: String?): Set<String> {
            if (value.isNullOrBlank()) return emptySet()
            return runCatching {
                val array = JSONArray(value)
                buildSet {
                    for (index in 0 until array.length()) {
                        array.optString(index).trim().takeIf { it.isNotEmpty() }?.let(::add)
                    }
                }
            }.getOrDefault(emptySet())
        }

        @JvmStatic
        fun encodeStringSet(values: Set<String>): String {
            return JSONArray().apply {
                values.map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .forEach(::put)
            }.toString()
        }
    }
}
