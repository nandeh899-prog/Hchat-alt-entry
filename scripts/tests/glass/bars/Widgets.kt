package android.widget
import android.view.*
class LinearLayout: ViewGroup() { companion object { const val HORIZONTAL=0 }; var orientation=0 }
class Button: View()
class EditText: View()
class ImageButton: View()

class ListView: ViewGroup() {
    var firstVisiblePosition=0
    var count=0
    var headerViewsCount=0
    var footerViewsCount=0
}

class TextView: View() { var currentTextColor = -1 }
