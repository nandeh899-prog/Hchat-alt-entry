package android.media
class MediaMetadataRetriever {
 fun setDataSource(path: String) {}
 fun extractMetadata(key: Int): String? = "1000"
 fun release() {}
 companion object { const val METADATA_KEY_DURATION = 9 }
}
