package android.app
object ActivityManager {
 class RunningAppProcessInfo { var importance=100; companion object {const val IMPORTANCE_FOREGROUND=100} }
 var importance=400
 fun getMyMemoryState(info:RunningAppProcessInfo) {info.importance=importance}
}
