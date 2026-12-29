package android.app
class Window { val decorView = android.view.ViewGroup() }
class Activity {
    val window = Window()
    var isDestroyed = false
    var isFinishing = false
}
