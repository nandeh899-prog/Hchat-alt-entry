package com.aeonlab.toolkit.hooks.items.chatmenulayout

private class Node(var parent: Node? = null, var painted: Boolean = false)

fun main() {
    val region = MenuGlassPolicy::wallpaperRegion
    check(region(100,100,100,100,-1,0,10,10) == null)
    check(region(100,100,100,100,0,91,10,10) == null)
    check(region(100,100,100,100,1,0,Int.MAX_VALUE,10) == null)
    check(region(0,100,100,100,0,0,10,10) == null)
    check(region(100,100,100,100,99,99,1,1)?.width == 1)
    val random = kotlin.random.Random(1187)
    repeat(5000) {
        val iw = random.nextInt(100,5000)
        val ih = random.nextInt(100,5000)
        val w = random.nextInt(1,1241)
        val h = random.nextInt(1,2773)
        val x = random.nextInt(1241-w)
        val y = random.nextInt(2773-h)
        val r = checkNotNull(region(iw,ih,1240,2772,x,y,w,h))
        check(r.width in 1..384 && r.height in 1..384)
        val sx = 1240.0 / iw
        val sy = 2772.0 / ih
        val fit = maxOf(sx,sy) <= minOf(sx,sy)*1.04
        fun axis(img:Int, anchor:Int, start:Int, span:Int, out:Int, scale:Float, offset:Float) {
            val ratio = if (fit) anchor.toDouble()/img else maxOf(sx,sy)
            for (edge in listOf(0,span)) {
                val src = img/2.0 + (start+edge-anchor/2.0)/ratio
                check(kotlin.math.abs(src*scale+offset-edge.toDouble()*out/span) < 0.02)
            }
        }
        axis(iw,1240,x,w,r.width,r.scaleX,r.translateX)
        axis(ih,2772,y,h,r.height,r.scaleY,r.translateY)
    }
    println("Menu region: 5000 mappings and 5 boundary cases passed")
    val outside = Node(null, true)
    val root = Node(outside)
    val card = Node(root, true)
    val scroll = Node(card)
    val rows = Node(scroll)
    val row = Node(rows)
    val a = Node(Node(row, true))
    val b = Node(Node(row))
    val c = Node(Node(rows, true))
    var count = 0
    fun expect(expected: Node?, vararg cells: Node) {
        check(MenuGlassPolicy.card(root, cells.toList(), { it.parent }, { it.painted }) === expected)
        count++
    }
    expect(null)
    expect(null, a)
    expect(card, a, b)
    expect(card, a, b, c)
    expect(card, c, b, a)
    expect(null, a, Node(outside))
    expect(null, a, Node())
    root.painted = true
    expect(card, a, c)
    card.painted = false
    expect(root, a, c)
    root.painted = false
    expect(null, a, c)
    rows.painted = true
    expect(rows, a, c)
    scroll.parent = scroll
    expect(null, a, b)
    println("Menu glass: $count checks passed")
}
