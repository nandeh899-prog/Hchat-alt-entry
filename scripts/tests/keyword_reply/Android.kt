package android.content
import java.io.File
class AssetManager(val root: File) {
    var fail = false
    fun open(name: String) = if (fail) throw java.io.FileNotFoundException(name) else File(root, name).inputStream()
}
class ApplicationInfo(val sourceDir: String)
class PackageManager(private val apk: File?) {
    fun getApplicationInfo(pkg: String, flags: Int): ApplicationInfo {
        val file = apk ?: throw IllegalArgumentException("unknown package: " + pkg)
        return ApplicationInfo(file.absolutePath)
    }
}
class Context(val filesDir: File, val assets: AssetManager, val packageManager: PackageManager = PackageManager(null)) {
    val applicationContext: Context? get()=this
    val cacheDir=File(filesDir,"cache").apply {mkdirs()}
    val applicationInfo = ApplicationInfo(filesDir.absolutePath)
}
