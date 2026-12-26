package android.widget

import android.content.Context
import android.view.View
import android.view.ViewGroup

class HorizontalScrollView(context: Context) : ViewGroup(context) {
    var isHorizontalScrollBarEnabled = true
}
class LinearLayout(context: Context) : ViewGroup(context) {
    var orientation = 0
    var gravity = 0
    companion object { const val HORIZONTAL = 0 }
}
open class FrameLayout(context: Context = Context()) : ViewGroup(context) {
    class LayoutParams(width: Int, height: Int) : ViewGroup.LayoutParams(width, height) {
        var topMargin: Int = 0
        var bottomMargin: Int = 0
    }
}
open class RelativeLayout(context: Context = Context()) : ViewGroup(context) {
    class LayoutParams(width: Int, height: Int) : ViewGroup.LayoutParams(width, height) {
        var topMargin: Int = 0
        var bottomMargin: Int = 0
        private val rules = mutableMapOf<Int, Int>()
        constructor(other: LayoutParams) : this(other.width, other.height) {
            rules.putAll(other.rules)
            topMargin = other.topMargin
            bottomMargin = other.bottomMargin
        }
        fun addRule(rule: Int, anchor: Int = -1) { rules[rule] = anchor }
        fun getRule(rule: Int) = rules[rule] ?: 0
    }
    companion object { const val ALIGN_PARENT_TOP = 10; const val BELOW = 3 }
}

class TextView(context: Context = Context()) : View(context)

class ListView : ViewGroup() {
    var footerViewsCount = 0
    var headerViewsCount = 0
    var firstVisiblePosition = 0
    var count = 0
    var isPressed = false
    var isInLayout = false
    var paddingTop = 0
    var paddingBottom = 0
    var paddingLeft = 0
    var paddingRight = 0
    fun setPadding(l: Int, t: Int, r: Int, b: Int) { paddingLeft=l; paddingTop=t; paddingRight=r; paddingBottom=b }
    var selection: Pair<Int, Int>? = null
    fun postOnAnimation(task: Runnable) = task.run()
    fun setSelectionFromTop(index: Int, offset: Int) { selection = index to offset }
}
