package com.aeonlab.toolkit.hooks.items.homesidebar

fun main() {
    val random = kotlin.random.Random(1186)
    fun verify(size: Int, gap: Int, limit: Int, spans: List<IntRange>) {
        val expected = if (size <= 0 || gap < 0 || limit < size) null else
            (gap..(limit - size)).firstOrNull { x ->
                spans.all { it.last <= it.first || x.toLong() + size + gap <= it.first ||
                    x.toLong() - gap >= it.last }
            }
        val actual = SidebarPolicy.entryLeft(size, gap, limit, spans)
        check(actual == expected) { "$size/$gap/$limit $spans: $actual != $expected" }
    }
    verify(40, 4, 44, emptyList())
    verify(40, 4, 43, emptyList())
    verify(40, 4, 180, listOf(48..110, 280..320))
    verify(40, 4, 180, listOf(90..110, 0..50, 20..70))
    verify(40, 4, 180, listOf(0..Int.MAX_VALUE))
    verify(Int.MAX_VALUE, 1, Int.MAX_VALUE, emptyList())
    verify(0, 4, 180, emptyList())
    verify(40, -1, 180, emptyList())
    repeat(10000) {
        verify(random.nextInt(1, 60), random.nextInt(0, 10), random.nextInt(0, 240),
            List(random.nextInt(0, 10)) {
                val x = random.nextInt(-30, 260)
                x..(x + random.nextInt(-3, 70))
            })
    }
    println("Sidebar entry: 10008 placement comparisons passed")
    val g = SidebarGesture()
    fun start(x: Float = 35f, edge: Float = 26f, width: Float = 30f) =
        g.start(x, 100f, edge, width)
    fun end(x: Float = 115f, y: Float = 102f) = g.step(x, y, 1, true)
    check(!start(25f))
    check(!start(56f))
    check(start(26f))
    check(end(70f))
    check(!end())
    check(!start(35f, 40f))
    check(start(70f, 26f, 52f))
    check(end())
    check(start())
    check(!end(78f))
    check(start())
    check(!g.step(36f, 114f, 1, false))
    check(!end())
    check(start())
    check(!g.step(48f, 100f, 2, false))
    check(!end())
    check(start())
    check(!g.step(24f, 100f, 1, false))
    check(!end())
    check(start())
    g.cancel()
    check(!end())
    check(start())
    check(!end(90f, 136f))
    check(SidebarPolicy.order("") == listOf("clock", "note", "links"))
    check(SidebarPolicy.order("links,unknown,links,note") == listOf("links", "note", "clock"))
    println("Sidebar gesture and card order: 25 checks passed")
}
