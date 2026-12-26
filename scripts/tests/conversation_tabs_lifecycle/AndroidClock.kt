package android.os
object SystemClock { fun uptimeMillis() = System.nanoTime() / 1000000L }
