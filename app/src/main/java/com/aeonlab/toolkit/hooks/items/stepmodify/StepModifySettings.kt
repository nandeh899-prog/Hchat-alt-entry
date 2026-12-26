package com.aeonlab.toolkit.hooks.items.stepmodify

import android.content.Context
import android.content.SharedPreferences
import com.aeonlab.toolkit.preferences.AeonLabStorage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object StepModifySettings {
    const val PREFS_NAME = "AeonLab_step_modify_config"

    const val KEY_STEPS = "steps"
    const val KEY_RANDOM_RANGE = "random_range"
    const val KEY_MIN_STEPS = "min_steps"
    const val KEY_MAX_STEPS = "max_steps"
    const val KEY_AUTO_DAILY = "auto_daily"
    const val KEY_LAST_UPLOAD_DATE = "last_upload_date"

    const val DEFAULT_STEPS = 8000
    const val DEFAULT_RANDOM_RANGE = false
    const val DEFAULT_MIN_STEPS = 3000
    const val DEFAULT_MAX_STEPS = 12000
    const val DEFAULT_AUTO_DAILY = false
    const val MAX_STEPS = 98800
    const val MIN_STEPS = 1

    fun preferences(context: Context): SharedPreferences =
        AeonLabStorage.preferences(context, PREFS_NAME)

    fun steps(context: Context): Int = preferences(context)
        .getInt(KEY_STEPS, DEFAULT_STEPS)
        .coerceIn(MIN_STEPS, MAX_STEPS)

    fun randomRange(context: Context): Boolean =
        preferences(context).getBoolean(KEY_RANDOM_RANGE, DEFAULT_RANDOM_RANGE)

    fun minSteps(context: Context): Int = preferences(context)
        .getInt(KEY_MIN_STEPS, DEFAULT_MIN_STEPS)
        .coerceIn(MIN_STEPS, MAX_STEPS)

    fun maxSteps(context: Context): Int = preferences(context)
        .getInt(KEY_MAX_STEPS, DEFAULT_MAX_STEPS)
        .coerceIn(MIN_STEPS, MAX_STEPS)

    /** 本次要上报的步数：区间模式取随机数，否则取固定值。 */
    fun resolveSteps(context: Context): Int {
        val fixed = steps(context)
        if (!randomRange(context)) return fixed
        val min = minSteps(context)
        val max = maxSteps(context)
        if (max <= min) return min
        return kotlin.random.Random.nextInt(min, max + 1).coerceIn(MIN_STEPS, MAX_STEPS)
    }

    fun autoDaily(context: Context): Boolean =
        preferences(context).getBoolean(KEY_AUTO_DAILY, DEFAULT_AUTO_DAILY)

    fun todayKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun lastUploadDate(context: Context): String =
        preferences(context).getString(KEY_LAST_UPLOAD_DATE, "").orEmpty()

    fun uploadedToday(context: Context): Boolean = lastUploadDate(context) == todayKey()

    fun markUploaded(context: Context) {
        preferences(context).edit().putString(KEY_LAST_UPLOAD_DATE, todayKey()).apply()
    }
}
