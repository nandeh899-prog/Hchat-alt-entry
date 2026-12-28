package com.aeonlab.toolkit.hooks.items.chatmenulayout

internal object MenuGlassPolicy {
    fun <T : Any> card(
        root: T, items: List<T>, parent: (T) -> T?, hasBackground: (T) -> Boolean
    ): T? {
        if (items.size < 2) return null
        fun path(item: T): List<T> {
            val result = ArrayList<T>()
            var current = item
            repeat(24) {
                val next = parent(current) ?: return emptyList()
                result.add(next)
                if (next === root) return result
                current = next
            }
            return emptyList()
        }
        val paths = items.map(::path)
        return paths.first().firstOrNull { candidate ->
            paths.all { chain -> chain.any { it === candidate } } && hasBackground(candidate)
        }
    }
}
