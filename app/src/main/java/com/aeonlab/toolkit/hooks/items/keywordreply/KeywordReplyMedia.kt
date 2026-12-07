package com.aeonlab.toolkit.hooks.items.keywordreply

import java.io.File

/** 网络下载不信任 URL 扩展名；沿用旧插件的头部嗅探和有界 MP4 轨道判定。 */
internal object KeywordReplyMedia {
    enum class Kind { IMAGE, GIF, AUDIO, VIDEO, UNKNOWN }
    private fun readPrefix(file: File, limit: Int): ByteArray = file.inputStream().use { input ->
        val bytes = ByteArray(minOf(file.length().coerceAtLeast(0), limit.toLong()).toInt())
        var size = 0
        while (size < bytes.size) {
            val count = input.read(bytes, size, bytes.size - size)
            if (count <= 0) break
            size += count
        }
        bytes.copyOf(size)
    }
    fun detect(file: File): Kind {
        if (!file.isFile || !file.canRead()) return Kind.UNKNOWN
        val header = readPrefix(file, 12)
        if (header.size < 8) return Kind.UNKNOWN
        fun at(offset: Int, value: String): Boolean {
            val bytes = value.toByteArray(Charsets.ISO_8859_1)
            return offset + bytes.size <= header.size && bytes.indices.all { header[offset + it] == bytes[it] }
        }
        fun b(i: Int) = header[i].toInt() and 255
        if (at(0, "GIF87a") || at(0, "GIF89a")) return Kind.GIF
        if ((b(0) == 255 && b(1) == 216) || at(0, "\u0089PNG\r\n\u001a\n") || at(0, "BM")) return Kind.IMAGE
        if (at(0, "RIFF")) return when {
            at(8, "WEBP") -> Kind.IMAGE
            at(8, "WAVE") -> Kind.AUDIO
            at(8, "AVI ") -> Kind.VIDEO
            else -> Kind.UNKNOWN
        }
        if (at(4, "ftyp")) {
            val bytes = readPrefix(file, 2 * 1024 * 1024)
            val tracks = String(bytes, Charsets.ISO_8859_1)
            return if (tracks.contains("soun") && !tracks.contains("vide")) Kind.AUDIO else Kind.VIDEO
        }
        if (b(0) == 0x1a && b(1) == 0x45 && b(2) == 0xdf && b(3) == 0xa3) return Kind.VIDEO
        if (at(0, "#!AMR") || at(0, "#!SILK_V3") || at(0, "ID3") || at(0, "fLaC") || at(0, "OggS") ||
            (b(0) == 2 && at(1, "#!SILK_V3")) || (b(0) == 255 && (b(1) and 0xe0) == 0xe0)) return Kind.AUDIO
        return Kind.UNKNOWN
    }

    fun localType(type: String, file: File): String? = when (detect(file)) {
        Kind.IMAGE -> if (type == "netImage") "image1" else null
        Kind.GIF -> when (type) { "netImage" -> "image1"; "netGif" -> "gif"; else -> null }
        Kind.AUDIO -> if (type == "netAudio") "localAudio" else null
        Kind.VIDEO -> if (type == "netVideo" || type == "netAudio") "video" else null
        Kind.UNKNOWN -> null
    }
}