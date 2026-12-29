package com.aeonlab.toolkit.hooks.items.chatmenulayout

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.ImageView
import com.aeonlab.toolkit.hooks.items.theme.ScreenAnchoredBitmapDrawable
import com.aeonlab.toolkit.ui.miuix.liquid.fastBoxBlurInPlace
import com.aeonlab.toolkit.utils.HLog
import java.lang.ref.WeakReference
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/** 只裁剪模块锚定壁纸，不绘制宿主视图或读取窗口内容。 */
internal object MenuWallpaper {
    private val main = Handler(Looper.getMainLooper())
    private val worker by lazy {
        ThreadPoolExecutor(
            0, 1, 15L, TimeUnit.SECONDS,
            ArrayBlockingQueue<Runnable>(3),
            ThreadPoolExecutor.DiscardOldestPolicy()
        )
    }

    private fun activity(context: Context): Activity? {
        var current = context
        repeat(12) {
            val candidate = current
            if (candidate is Activity) return candidate
            current = (candidate as? ContextWrapper)?.baseContext ?: return null
        }
        return null
    }

    internal fun source(decor: View): ScreenAnchoredBitmapDrawable? {
        val layer = decor.findViewWithTag<View>("hchat_home_image_layer")
        if (layer is ImageView && layer.isShown && layer.alpha > 0.1f) {
            (layer.drawable as? ScreenAnchoredBitmapDrawable)?.let { return it }
        }
        return decor.background as? ScreenAnchoredBitmapDrawable
    }

    fun request(card: View, callback: (View, Bitmap) -> Unit) {
        val owner = activity(card.context) ?: return
        if (owner.isFinishing || owner.isDestroyed || !card.isAttachedToWindow) return
        val decor = owner.window.decorView
        if (decor.applicationWindowToken == null ||
            card.applicationWindowToken != decor.applicationWindowToken) return
        val wallpaper = source(decor) ?: return
        val image = wallpaper.sourceBitmap()
        if (image.isRecycled || image.config == Bitmap.Config.HARDWARE) return
        val dims = wallpaper.anchorDims()
        if (dims.size != 2 || dims[0] != decor.width || dims[1] != decor.height) return
        val origin = IntArray(2)
        val pos = IntArray(2)
        decor.getLocationOnScreen(origin)
        card.getLocationOnScreen(pos)
        val width = card.width
        val height = card.height
        val region = MenuGlassPolicy.wallpaperRegion(
            image.width, image.height, dims[0], dims[1],
            pos[0] - origin[0], pos[1] - origin[1], width, height
        ) ?: return
        val ref = WeakReference(card)
        val decorRef = WeakReference(decor)
        val generation = image.generationId
        val radius = (10f * card.resources.displayMetrics.density *
            region.width / width).roundToInt().coerceIn(1, 18)
        worker.execute {
            val result = runCatching {
                if (image.isRecycled || image.generationId != generation) return@execute
                val sample = Bitmap.createBitmap(region.width, region.height, Bitmap.Config.ARGB_8888)
                val matrix = Matrix().apply {
                    setScale(region.scaleX, region.scaleY)
                    postTranslate(region.translateX, region.translateY)
                }
                Canvas(sample).drawBitmap(image, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
                fastBoxBlurInPlace(sample, radius, 3)
                sample
            }.onFailure {
                HLog.e("[MenuWallpaper] 壁纸区域处理失败", it)
            }.getOrNull() ?: return@execute
            main.post {
                runCatching {
                    val target = ref.get() ?: return@runCatching
                    val host = decorRef.get() ?: return@runCatching
                    if (!target.isAttachedToWindow || !target.isShown ||
                        !host.isAttachedToWindow || target.width != width ||
                        target.height != height || image.isRecycled ||
                        image.generationId != generation ||
                        source(host)?.holds(image) != true) return@runCatching
                    val current = IntArray(2)
                    target.getLocationOnScreen(current)
                    if (!current.contentEquals(pos)) return@runCatching
                    callback(target, result)
                }.onFailure { HLog.e("[MenuWallpaper] 应用区域背景失败", it) }
            }
        }
    }
}
