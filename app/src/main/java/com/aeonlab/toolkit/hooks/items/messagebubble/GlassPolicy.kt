package com.aeonlab.toolkit.hooks.items.messagebubble

internal object GlassPolicy {
    enum class Mode { NATIVE, IMAGE, GLASS }
    fun mode(glass: Boolean, images: Boolean, general: Boolean): Mode = when {
        glass && general -> Mode.GLASS
        images -> Mode.IMAGE
        else -> Mode.NATIVE
    }
}
