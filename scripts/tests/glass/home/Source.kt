package com.aeonlab.toolkit.hooks.items.chatmenulayout
import android.view.View
import android.graphics.Bitmap
class Source(val image: Bitmap, var w: Int, var h: Int) {
    fun sourceBitmap() = image
    fun anchorDims() = intArrayOf(w,h)
}
object MenuWallpaper {
    var current: Source? = null
    val pending = mutableListOf<(View,Bitmap) -> Unit>()
    fun source(decor: View) = current
    fun request(card: View, callback:(View,Bitmap) -> Unit) { pending.add(callback) }
}
