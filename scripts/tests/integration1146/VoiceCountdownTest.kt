package com.aeonlab.toolkit.hooks.items.voicecountdown
fun main() {
    val m = VoiceCountdownModel
    fun sample(wide: Boolean, size: Int, mode: Int, count: Int): ByteArray {
        val prefix = (if (wide) "#!AMR-WB\n" else "#!AMR\n").toByteArray()
        return prefix + ByteArray(size * count) { if (it % size == 0) ((mode shl 3) or 4).toByte() else 0 }
    }
    val nb = sample(false, 32, 7, 50)
    check(m.amrDurationMillis(nb) == 1000)
    check(m.amrDurationMillis(sample(true, 61, 8, 100)) == 2000)
    check(m.amrDurationMillis(sample(false, 13, 0, 3000)) == 60000)
    check(m.amrDurationMillis(sample(false, 13, 0, 3001)) == null)
    check(m.amrDurationMillis(nb.copyOf(nb.size - 1)) == null)
    check(m.amrDurationMillis("#!SILK_V3".toByteArray()) == null)
    check(m.remainingMillis(1100, 3000) == 1900L)
    check(m.remainingMillis(4000, 3000) == 0L)
    check(m.formatBubbleRemaining(1900) == "2″")
    check(m.formatBubbleRemaining(1) == "1″")
    check(m.formatBubbleRemaining(0) == "0″")
    println("VoiceCountdown: 11 passed")
}
