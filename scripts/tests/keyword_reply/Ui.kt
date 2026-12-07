package com.aeonlab.toolkit.ui
interface FeatureSettingsProvider { companion object { const val CATEGORY_PRACTICAL = "practical" } }
open class SimpleFeatureSettingsProvider protected constructor(id: String, name: String, summary: String, category: String)

object SettingsUI {fun show(context:android.content.Context) {}}
