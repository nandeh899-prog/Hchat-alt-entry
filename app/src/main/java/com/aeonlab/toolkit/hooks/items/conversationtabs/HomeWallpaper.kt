package com.aeonlab.toolkit.hooks.items.conversationtabs

import android.graphics.Bitmap
import android.os.SystemClock
import android.view.View
import com.aeonlab.toolkit.hooks.items.chatmenulayout.MenuWallpaper
import java.lang.ref.WeakReference

/** One instance per home decor. Only the theme bitmap is sampled, never the UI. */
internal class HomeWallpaper {
    private val cache = HomeSampleCache<Bitmap, Bitmap>()
    private var owner: WeakReference<View>? = null

    fun clear() {
        owner = null
        cache.clear()
    }

    fun resolve(decor: View, enabled: Boolean): Bitmap? {
        if (!enabled || !decor.isAttachedToWindow || !decor.isShown ||
            decor.width <= 0 || decor.height <= 0) {
            clear()
            return null
        }
        if (owner?.get() !== decor) {
            clear()
            owner = WeakReference(decor)
        }
        val wallpaper = MenuWallpaper.source(decor)
        val image = wallpaper?.sourceBitmap()
        if (wallpaper == null || image == null || image.isRecycled ||
            image.config == Bitmap.Config.HARDWARE) {
            cache.clear()
            return null
        }
        val dims = wallpaper.anchorDims()
        if (dims.size != 2 || dims[0] != decor.width || dims[1] != decor.height) {
            cache.clear()
            return null
        }
        if (cache.value?.isRecycled == true) cache.clear()
        val ticket = cache.request(image, image.generationId, decor.width, decor.height,
            SystemClock.uptimeMillis()) ?: return cache.value
        val weak = WeakReference(this)
        MenuWallpaper.request(decor) { target, result ->
            val current = weak.get() ?: return@request
            if (current.owner?.get() !== target || result.isRecycled) return@request
            val active = MenuWallpaper.source(target) ?: return@request
            val src = active.sourceBitmap()
            val size = active.anchorDims()
            if (src.isRecycled || size.size != 2 || size[0] != target.width ||
                size[1] != target.height) return@request
            if (current.cache.accept(ticket, src, src.generationId, target.width,
                    target.height, result)) target.postInvalidateOnAnimation()
        }
        return cache.value
    }
}
