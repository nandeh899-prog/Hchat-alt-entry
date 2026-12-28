package com.aeonlab.toolkit.hooks.items.conversationtabs

internal object HomeRowPolicy {
    fun eligible(first: Int, index: Int, count: Int, headers: Int, footers: Int): Boolean {
        if (first !in 0 until count || index !in 0 until (count - first)) return false
        if (headers !in 0..count || footers !in 0..(count - headers)) return false
        return first + index in headers until (count - footers)
    }
}
