package android.view
import android.graphics.drawable.Drawable
open class View {
    companion object { const val GONE = 8 }
    interface OnAttachStateChangeListener {
        fun onViewAttachedToWindow(v: View)
        fun onViewDetachedFromWindow(v: View)
    }
    var parent: ViewGroup? = null
    var visibility = 0
    var isAttachedToWindow = true
    var clipToOutline = false
    var backgroundTintList: Any? = null
    var isPaddingRelative = false
    var paddingLeft = 1
    var paddingRight = 2
    var paddingTop = 3
    var paddingBottom = 4
    val paddingStart get() = paddingLeft
    val paddingEnd get() = paddingRight
    var background: Drawable? = null
        set(value) { field = value; setPadding(0,0,0,0) }
    fun setPadding(l:Int,t:Int,r:Int,b:Int) {
        paddingLeft=l; paddingRight=r; paddingTop=t; paddingBottom=b; isPaddingRelative=false
    }
    fun setPaddingRelative(l:Int,t:Int,r:Int,b:Int) { setPadding(l,t,r,b); isPaddingRelative=true }
    val listeners = mutableListOf<OnAttachStateChangeListener>()
    fun addOnAttachStateChangeListener(l:OnAttachStateChangeListener) { listeners.add(l) }
    fun removeOnAttachStateChangeListener(l:OnAttachStateChangeListener) { listeners.remove(l) }
    fun detach() { isAttachedToWindow=false; listeners.toList().forEach { it.onViewDetachedFromWindow(this) } }
    val pending = mutableListOf<Runnable>()
    fun post(r:Runnable) = pending.add(r)
    fun removeCallbacks(r:Runnable) = pending.remove(r)
    fun flush() { val copy=pending.toList(); pending.clear(); copy.forEach { it.run() } }
    val resources = Resources()
}
class Resources { val displayMetrics=Metrics(); val configuration=android.content.res.Configuration() }
class Metrics { val density=2f }
open class ViewGroup: View() {
    val children = mutableListOf<View>()
    val childCount get() = children.size
    fun getChildAt(i:Int) = children[i]
    fun <T:View> add(v:T):T { children.add(v); v.parent=this; return v }
}
