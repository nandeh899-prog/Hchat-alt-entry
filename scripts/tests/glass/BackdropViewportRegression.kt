package com.aeonlab.toolkit.ui.miuix.liquid

import kotlin.math.abs
import kotlin.random.Random

fun main() {
    val a = BackdropViewport()
    val b = BackdropViewport()
    val r = Random(1186)
    repeat(10000) {
        val w = r.nextInt(320, 4097)
        val h = r.nextInt(480, 5001)
        val sw = r.nextInt(64, 385)
        val sh = r.nextInt(64, 385)
        val top = r.nextInt(-300, h).toFloat() + .25f
        val dy = r.nextInt(40, 320)
        val x = r.nextInt(0, 80).toFloat() + .5f
        check(a.update(w, h, x, top))
        check(b.update(w, h, x, top + dy))
        check(abs((dy + a.y) / a.scaleY(sh) - b.y / b.scaleY(sh)) < .001f)
        check(abs((a.x + 100f) / a.scaleX(sw) - (x + 100.0) * sw / w) < .001)
        check(a.update(w, h, x, top - 37f))
        check(abs((a.y + 37f) / a.scaleY(sh) - top.toDouble() * sh / h) < .001)
    }
    check(!a.update(0, 1080, 0f, 0f))
    check(!a.update(720, -1, 0f, 0f))
    check(!a.update(720, 1080, Float.NaN, 0f))
    check(!a.update(720, 1080, 0f, Float.POSITIVE_INFINITY))
    check(a.width == 0 && a.height == 0)
    println("BackdropViewport: 10000 randomized cases + invalidation passed")
}
