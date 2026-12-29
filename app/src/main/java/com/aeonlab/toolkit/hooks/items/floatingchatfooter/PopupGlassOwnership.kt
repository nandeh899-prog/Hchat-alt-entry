package com.aeonlab.toolkit.hooks.items.floatingchatfooter

import android.view.View
import java.util.WeakHashMap

/** Prevent legacy bitmap styling from overwriting an active Compose popup session. */
internal object PopupGlassOwnership {
    private val owners = WeakHashMap<View, Boolean>()

    @Synchronized fun claim(content: View) { owners[content] = true }
    @Synchronized fun release(content: View) { owners.remove(content) }
    @Synchronized fun isClaimed(content: View): Boolean = owners.containsKey(content)
}
