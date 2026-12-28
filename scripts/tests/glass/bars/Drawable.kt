package android.graphics.drawable
import android.graphics.*
open class Drawable(val isStateful:Boolean=false) {
    var bounds = Rect(0,0,0,0)
    fun setBounds(l:Int,t:Int,r:Int,b:Int) { bounds=Rect(l,t,r,b) }
    open fun draw(canvas:Canvas) {}
    open fun setAlpha(alpha:Int) {}
    open fun setColorFilter(colorFilter:ColorFilter?) {}
    open fun getOpacity() = 0
}
class ColorDrawable(val color:Int): Drawable()
