package android.os
object Looper {
    fun myLooper() = this
    fun getMainLooper() = this
}
class Handler(looper: Looper) {
    fun post(task: Runnable): Boolean { task.run(); return true }
}
