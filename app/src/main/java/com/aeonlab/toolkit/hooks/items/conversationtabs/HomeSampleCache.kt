package com.aeonlab.toolkit.hooks.items.conversationtabs

import java.lang.ref.WeakReference

/** Main-thread only. One window, one downsampled bitmap, no strong source reference. */
internal class HomeSampleCache<S : Any, T : Any> {
    private var source: WeakReference<S>? = null
    private var generation = 0
    private var width = 0
    private var height = 0
    private var ticket = 0L
    private var requestedAt: Long? = null
    var value: T? = null
        private set

    fun clear() {
        ticket++
        source = null
        requestedAt = null
        value = null
    }

    fun request(image: S, version: Int, w: Int, h: Int, now: Long): Long? {
        if (w <= 0 || h <= 0) {
            clear()
            return null
        }
        if (source?.get() !== image || generation != version || width != w || height != h) {
            clear()
            source = WeakReference(image)
            generation = version
            width = w
            height = h
        }
        if (value != null) return null
        // The bounded worker may discard an old task without notifying the caller.
        requestedAt?.let { if (now - it in 0L until 3000L) return null }
        requestedAt = now
        return ++ticket
    }

    fun accept(id: Long, image: S, version: Int, w: Int, h: Int, result: T): Boolean {
        if (id != ticket || requestedAt == null || source?.get() !== image ||
            version != generation || w != width || h != height) return false
        requestedAt = null
        value = result
        return true
    }
}
