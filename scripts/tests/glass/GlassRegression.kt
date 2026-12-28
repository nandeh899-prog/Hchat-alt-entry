package com.aeonlab.toolkit.hooks.items.messagebubble

fun main() {
    val expected = listOf("NATIVE", "NATIVE", "IMAGE", "IMAGE", "NATIVE", "GLASS", "IMAGE", "GLASS")
    repeat(8) { i ->
        check(GlassPolicy.mode(i and 4 != 0, i and 2 != 0, i and 1 != 0).name == expected[i])
    }
    println("Glass selection: 8 combinations passed")
}
