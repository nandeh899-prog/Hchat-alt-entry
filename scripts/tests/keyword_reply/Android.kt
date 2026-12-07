package android.content
import java.io.File
class AssetManager(val root: File) {
    var fail = false
    fun open(name: String) = if (fail) throw java.io.FileNotFoundException(name) else File(root, name).inputStream()
}
class Context(val filesDir: File, val assets: AssetManager)
