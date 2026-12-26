package com.aeonlab.toolkit.hooks.items.voicecountdown

/** 语音播放倒计时的纯逻辑：剩余秒数计算与文案，便于单测。 */
internal object VoiceCountdownModel {
    /** 只看不超过该时长的音频，避免把音乐/视频也当成语音。 */
    const val MAX_VOICE_DURATION_MS = 60_000

    fun looksLikeVoice(durationMs: Int, sourcePath: String?): Boolean {
        if (durationMs <= 0) return false
        val path = sourcePath?.lowercase().orEmpty()
        if (path.isNotEmpty()) {
            val voicePath = path.contains("voice2") || path.contains("/voice/") ||
                path.endsWith(".amr") || path.endsWith(".silk") || path.contains(".amr.") ||
                path.contains(".silk.") || path.contains("_voice")
            if (voicePath) return durationMs <= MAX_VOICE_DURATION_MS
        }
        return durationMs <= MAX_VOICE_DURATION_MS
    }

    /** 剩余毫秒数（未开始播放时返回总时长，播放结束返回 0）。 */
    fun remainingMillis(elapsedMs: Long, durationMs: Int): Long {
        if (durationMs <= 0) return 0L
        return (durationMs - elapsedMs.coerceAtLeast(0L)).coerceIn(0L, durationMs.toLong())
    }

    /**
     * 直接从 AMR 文件头计算时长：微信语音 .amr 是标准 AMR-NB 帧序列，每帧 20ms。
     * 返回 null 表示文件不是标准 AMR。
     */
    fun amrDurationMillis(bytes: ByteArray): Int? {
        val headerLength = when {
            bytes.size >= 9 && String(bytes, 0, 9, Charsets.US_ASCII) == "#!AMR-WB\n" -> 9
            bytes.size >= 6 && String(bytes, 0, 6, Charsets.US_ASCII) == "#!AMR\n" -> 6
            else -> return null
        }
        // AMR-NB 每个帧头低 4 位为模式，帧长（含帧头）固定表。
        val frameSizes = intArrayOf(12, 13, 15, 17, 19, 20, 26, 31)
        var index = headerLength
        var frames = 0
        while (index + 1 <= bytes.size) {
            val mode = (bytes[index].toInt() ushr 3) and 0x0F
            if (mode >= frameSizes.size) break
            val size = frameSizes[mode]
            if (index + size > bytes.size) break
            index += size
            frames++
            if (frames > MAX_AMR_FRAMES) break
        }
        if (frames <= 0) return null
        return frames * 20
    }

    private const val MAX_AMR_FRAMES = 3000

    /**
     * 文件头/解码器都拿不到时长时的兜底估算：AMR-NB 语音平均约 1.6KB/秒。
     * 只用于让倒计时可用，精度有限（日志会标记 estimate）。
     */
    fun estimatedAmrDurationMillis(sizeBytes: Long): Int? {
        if (sizeBytes < 100L || sizeBytes > 200_000L) return null
        val millis = (sizeBytes * 1000L / 1600L).toInt().coerceIn(1000, MAX_VOICE_DURATION_MS)
        return millis
    }

    /** 倒计时文案：剩余 0 秒时显示 0″，其余向上取整，避免出现比实际少的错觉。 */
    /** 会话标题与 contact displayName 的匹配：微信标题常只显示备注，displayName 可能带 "(昵称)" 后缀。 */
    fun titleMatches(title: String?, expected: String?): Boolean {
        val actual = title?.trim().orEmpty()
        val want = expected?.trim().orEmpty()
        if (actual.isEmpty() || want.isEmpty()) return false
        if (actual == want) return true
        if (want.startsWith(actual + " ")) return true
        if (actual.startsWith(want + " ")) return true
        // 群聊标题会带成员数，如「最亲的人(5)」；单聊/群聊都可能带备注后缀。
        if (actual.matches(Regex("^" + Regex.escape(want) + "\\(\\d+\\)$"))) return true
        return false
    }

    /** 会话标题上显示的剩余秒数；向下取整，保证开始时与微信消息上显示的 N″ 一致。 */
    fun formatBubbleRemaining(remainingMillis: Long): String {
        val seconds = remainingMillis.coerceAtLeast(0L) / 1000L
        return seconds.toString() + "″"
    }

    fun formatRemaining(remainingMillis: Long): String {
        val seconds = if (remainingMillis <= 0L) 0L else (remainingMillis + 999L) / 1000L
        return "剩余 " + seconds + "″"
    }
}
