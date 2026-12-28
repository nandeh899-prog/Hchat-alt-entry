package android.graphics
data class Rect(val left:Int,val top:Int,val right:Int,val bottom:Int)
object Color {
    fun alpha(c:Int) = c ushr 24
    fun luminance(c:Int) = (c and 255)/255f
}
