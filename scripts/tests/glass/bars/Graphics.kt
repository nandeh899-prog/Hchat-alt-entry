package android.graphics
data class Rect(val left:Int,val top:Int,val right:Int,val bottom:Int)
object Color {
    fun alpha(c:Int) = c ushr 24
    fun luminance(c:Int) = (c and 255)/255f
}

class ColorFilter
object PixelFormat { const val TRANSLUCENT = -3 }
class Paint(flags:Int) {
    companion object { const val ANTI_ALIAS_FLAG=1 }
    enum class Style { STROKE }
    var style=Style.STROKE
    var strokeWidth=0f
    var color=0
}
class Canvas {
    var depth=0
    var clip=Rect(0,0,0,0)
    val lines=mutableListOf<List<Float>>()
    fun save()=++depth
    fun restoreToCount(n:Int) { check(depth==n); depth-- }
    fun clipRect(l:Int,t:Int,r:Int,b:Int) { clip=Rect(l,t,r,b) }
    fun drawRoundRect(x:Float,y:Float,r:Float,b:Float,rx:Float,ry:Float,p:Paint) {
        lines.add(listOf(x,y,r,b,rx,ry,p.strokeWidth))
    }
}

class Bitmap
