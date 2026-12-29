package android.view
import android.graphics.drawable.Drawable
class ViewTreeObserver {
    fun interface OnGlobalLayoutListener { fun onGlobalLayout() }
    fun interface OnPreDrawListener { fun onPreDraw(): Boolean }
    var isAlive = true
    val globals = mutableListOf<OnGlobalLayoutListener>()
    val draws = mutableListOf<OnPreDrawListener>()
    fun addOnGlobalLayoutListener(l: OnGlobalLayoutListener) { globals.add(l) }
    fun removeOnGlobalLayoutListener(l: OnGlobalLayoutListener) { globals.remove(l) }
    fun addOnPreDrawListener(l: OnPreDrawListener) { draws.add(l) }
    fun removeOnPreDrawListener(l: OnPreDrawListener) { draws.remove(l) }
    fun frame(layout: Boolean = false) {
        if (layout) globals.toList().forEach { it.onGlobalLayout() }
        draws.toList().forEach { check(it.onPreDraw()) }
    }
}
open class View {
    val viewTreeObserver = ViewTreeObserver()
    companion object { const val VISIBLE = 0; const val GONE = 8 }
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
    val context = android.content.SharedPreferences()
    var width = 600
    var height = 120
    var x = 0f
    var y = 0f
    var alpha = 1f
    var isPressed = false
    var isShown = true
    var isLayoutRequested = false
    var scaleX = 1f
    var scaleY = 1f
    var clipBounds: Any? = null
    val overlay = mutableListOf<Drawable>()
    fun interface OnLayoutChangeListener {
        fun layout(v: View, a:Int,b:Int,c:Int,d:Int,e:Int,f:Int,g:Int,h:Int)
    }
    val layouts = mutableListOf<OnLayoutChangeListener>()
    fun addOnLayoutChangeListener(l:OnLayoutChangeListener) { layouts.add(l) }
    fun removeOnLayoutChangeListener(l:OnLayoutChangeListener) { layouts.remove(l) }
    fun relayout() = layouts.toList().forEach { it.layout(this,0,0,width,height,0,0,0,0) }
    fun attach() { isAttachedToWindow=true; listeners.toList().forEach { it.onViewAttachedToWindow(this) } }
}
class Resources { val displayMetrics=Metrics(); val configuration=android.content.res.Configuration() }
class Metrics { val density=2f }
open class ViewGroup: View() {
    val children = mutableListOf<View>()
    val childCount get() = children.size
    fun getChildAt(i:Int) = children[i]
    fun <T:View> add(v:T):T { children.add(v); v.parent=this; return v }
}
