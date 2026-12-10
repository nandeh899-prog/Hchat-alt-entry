package com.aeonlab.toolkit.hooks.items.autoreply

import java.io.File

/** 合成返回文件的所有权交给本类；正常、失败和晚到取消均清理，不删除调用者目录。 */
internal object XiaozhiQuestionAudio {
    fun pcm16k(text: String, valid: () -> Boolean,
        synthesize: (String, () -> Boolean) -> File?,
        decode: (File, File) -> Int): ByteArray {
        if (!valid()) return ByteArray(0)
        val audio = synthesize(text, valid) ?: return ByteArray(0)
        var pcm: File? = null
        return try {
            if (!valid()) return ByteArray(0)
            pcm = File.createTempFile("question_", ".pcm", audio.parentFile)
            val rate = decode(audio, pcm)
            if (!valid()) return ByteArray(0)
            require(rate in 8000..192000) { "无效提问音频采样率" }
            require(pcm.length() in 2..(32L * 1024 * 1024) && pcm.length() % 2L == 0L) { "无效提问PCM" }
            val bytes = pcm.readBytes()
            val samples = bytes.size / 2
            val size = (samples.toLong() * 16000 / rate).toInt().coerceAtLeast(1)
            val out = ByteArray(size * 2)
            fun sample(i: Int): Int = ((bytes[i * 2].toInt() and 255) or (bytes[i * 2 + 1].toInt() shl 8)).toShort().toInt()
            for (i in 0 until size) {
                if (i % 4096 == 0 && !valid()) return ByteArray(0)
                val position = i.toDouble() * rate / 16000
                val left = position.toInt().coerceIn(0, samples - 1)
                val right = (left + 1).coerceAtMost(samples - 1)
                val fraction = position - left
                val value = (sample(left) * (1 - fraction) + sample(right) * fraction).toInt().coerceIn(-32768, 32767)
                out[i * 2] = value.toByte()
                out[i * 2 + 1] = (value shr 8).toByte()
            }
            if (valid()) out else ByteArray(0)
        } finally {
            pcm?.delete()
            audio.delete()
            audio.parentFile?.delete() // 仅删除已空的合成请求子目录。
        }
    }
}
