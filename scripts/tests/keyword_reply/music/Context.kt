package android.content
import java.io.File
open class Context(val cacheDir: File) { val applicationContext: Context get() = this }
