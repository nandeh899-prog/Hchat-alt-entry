package com.aeonlab.toolkit.hooks.items.conversationtabs

fun main() {
    testRowBinding()
    var checks = 0
    fun verify(first: Int, index: Int, count: Int, headers: Int, footers: Int, expected: Boolean) {
        check(HomeRowPolicy.eligible(first, index, count, headers, footers) == expected) {
            "first=$first index=$index count=$count headers=$headers footers=$footers"
        }
        checks++
    }
    for (headers in 0..3) for (footers in 0..3) for (body in 0..12) {
        val rows = List(headers) { false } + List(body) { true } + List(footers) { false }
        for (first in 0..rows.size) {
            val visible = rows.drop(first)
            for (i in -1..visible.size) {
                verify(first, i, rows.size, headers, footers, visible.getOrNull(i) == true)
            }
        }
    }
    verify(-1, 1, 5, 0, 0, false)
    verify(0, 0, -1, 0, 0, false)
    verify(0, 0, 5, -1, 0, false)
    verify(0, 1, 5, 0, -1, false)
    verify(0, 3, 5, 3, 3, false)
    verify(1, Int.MAX_VALUE, Int.MAX_VALUE, 0, 0, false)
    verify(Int.MAX_VALUE - 1, 0, Int.MAX_VALUE, 0, 0, true)
    println("Home row policy: $checks checks passed")
}
