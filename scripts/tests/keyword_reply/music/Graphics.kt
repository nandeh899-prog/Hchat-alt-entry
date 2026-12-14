package android.graphics
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.OutputStream
import javax.imageio.ImageIO
class Bitmap(val image: BufferedImage) {
    val width get() = image.width
    val height get() = image.height
    enum class CompressFormat { JPEG, PNG }
    fun hasAlpha() = image.colorModel.hasAlpha()
    fun compress(format: CompressFormat, quality: Int, output: OutputStream): Boolean {
        if (format == CompressFormat.PNG) {
            return ImageIO.write(image, "png", output)
        }
        val writer = ImageIO.getImageWritersByFormatName("jpg").next()
        val stream = ImageIO.createImageOutputStream(output)
        try {
            writer.output = stream
            val params = writer.defaultWriteParam
            params.compressionMode = javax.imageio.ImageWriteParam.MODE_EXPLICIT
            params.compressionQuality = quality / 100f
            writer.write(null, javax.imageio.IIOImage(image, null, null), params)
            stream.flush()
            return true
        } finally { writer.dispose(); stream.close() }
    }
    fun recycle() { image.flush() }
    companion object {
        fun createScaledBitmap(source: Bitmap, w: Int, h: Int, filter: Boolean): Bitmap {
            val image = BufferedImage(w, h, if (source.image.colorModel.hasAlpha()) BufferedImage.TYPE_INT_ARGB else BufferedImage.TYPE_INT_RGB)
            image.createGraphics().let { it.drawImage(source.image, 0, 0, w, h, null); it.dispose() }
            return Bitmap(image)
        }
    }
}
object BitmapFactory {
    class Options { var inJustDecodeBounds = false; var inSampleSize = 0; var outWidth = -1; var outHeight = -1 }
    fun decodeByteArray(bytes: ByteArray, offset: Int, length: Int, options: Options): Bitmap? {
        val image = ImageIO.read(ByteArrayInputStream(bytes, offset, length)) ?: return null
        options.outWidth = image.width; options.outHeight = image.height
        if (options.inJustDecodeBounds) { image.flush(); return null }
        val bitmap = Bitmap(image)
        if (options.inSampleSize == 1) return bitmap
        val sampled = Bitmap.createScaledBitmap(bitmap, maxOf(1, image.width / options.inSampleSize), maxOf(1, image.height / options.inSampleSize), true)
        bitmap.recycle(); return sampled
    }
}
