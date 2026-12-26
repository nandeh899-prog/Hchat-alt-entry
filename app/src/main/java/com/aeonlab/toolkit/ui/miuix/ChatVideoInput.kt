package com.aeonlab.toolkit.ui.miuix

import android.app.Activity
import android.content.Context
import com.aeonlab.toolkit.hooks.items.audiotransform.AudioTransformFeature

internal object ChatVideoInput {
    private val inputs = java.util.WeakHashMap<Activity, String>()
    fun open(activity: Activity, path: String): Boolean {
        inputs[activity] = path
        val opened = runCatching { MiuixSettingsPage.showFeature(activity, AudioTransformFeature.ID) }.getOrDefault(false)
        if (!opened) inputs.remove(activity)
        else activity.window.decorView.postDelayed({ inputs.remove(activity, path) }, 5000L)
        return opened
    }
    fun take(context: Context): String? = (context as? Activity)?.let { inputs.remove(it) }
}
