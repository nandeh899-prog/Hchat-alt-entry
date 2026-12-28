package com.aeonlab.toolkit.hooks.items.chatmenulayout

private class Node(var parent: Node? = null, var painted: Boolean = false)

fun main() {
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
