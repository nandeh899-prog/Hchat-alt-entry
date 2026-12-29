package com.aeonlab.toolkit.ui.miuix.liquid

/** One per card, updated in place. Coordinates refer to the already cropped window
 * sample, including the card inset. Negative origins are valid for clipped rows. */
internal class BackdropViewport {
    var x = 0f
        private set
    var y = 0f
        private set
    var width = 0
        private set
    var height = 0
        private set

    fun update(windowWidth: Int, windowHeight: Int, left: Float, top: Float): Boolean {
        if (windowWidth <= 0 || windowHeight <= 0 || !left.isFinite() || !top.isFinite()) {
            width = 0
            height = 0
            return false
        }
        width = windowWidth
        height = windowHeight
        x = left
        y = top
        return true
    }

    fun scaleX(sampleWidth: Int) = width.toFloat() / sampleWidth
    fun scaleY(sampleHeight: Int) = height.toFloat() / sampleHeight
}
