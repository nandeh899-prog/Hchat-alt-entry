package com.aeonlab.toolkit.hooks.items.conversationtabs

fun main() {
    val cache = HomeSampleCache<Any, String>()
    val a = Any()
    val b = Any()
    val first = cache.request(a, 1, 720, 1280, 0)!!
    repeat(120) { check(cache.request(a, 1, 720, 1280, it * 16L) == null) }
    check(cache.request(a, 1, 720, 1280, 2999) == null)
    val retry = cache.request(a, 1, 720, 1280, 3000)!!
    check(!cache.accept(first, a, 1, 720, 1280, "old"))
    check(!cache.accept(retry, b, 1, 720, 1280, "wrong image"))
    check(!cache.accept(retry, a, 2, 720, 1280, "wrong generation"))
    check(!cache.accept(retry, a, 1, 1280, 720, "wrong size"))
    check(cache.accept(retry, a, 1, 720, 1280, "ok"))
    check(!cache.accept(retry, a, 1, 720, 1280, "duplicate"))
    check(cache.request(a, 1, 720, 1280, 9000) == null && cache.value == "ok")
    val updated = cache.request(a, 2, 720, 1280, 9001)!!
    check(cache.value == null)
    val rotated = cache.request(a, 2, 1280, 720, 9002)!!
    check(!cache.accept(updated, a, 2, 720, 1280, "stale"))
    val replaced = cache.request(b, 2, 1280, 720, 9003)!!
    check(!cache.accept(rotated, a, 2, 1280, 720, "stale"))
    cache.clear()
    check(!cache.accept(replaced, b, 2, 1280, 720, "disabled"))
    val pending = cache.request(b, 2, 1280, 720, 9004)!!
    check(cache.request(b, 2, 0, 720, 9005) == null)
    check(!cache.accept(pending, b, 2, 1280, 720, "invalid"))
    check(cache.value == null)
    println("Home sample cache: deduplication, retry, rotation, replacement and disposal passed")
}
