package android.content
import java.io.File
class AssetManager(val root: File) { fun open(name: String) = File(root, name).inputStream() }
class Context(val filesDir: File, val assets: AssetManager)
