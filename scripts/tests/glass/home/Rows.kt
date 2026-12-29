package com.aeonlab.toolkit.hooks.items.conversationtabs

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.ListView
import com.aeonlab.toolkit.ui.miuix.liquid.LiquidGlassDrawable

fun testRows() {
    val decor = ViewGroup().apply { y = 15f }
    val list = decor.add(ListView()).apply { count = 1 }
    val row = list.add(ViewGroup()).apply { y = 29f }
    row.add(View())
    val rows = HomeCardRows()
    val canvas = Canvas()
    val sample = Bitmap()
    repeat(120) { rows.sync(decor,list,sample,false,true) }
    check(row.invalidations == 1)
    rows.draw(row,canvas)
    check(LiquidGlassDrawable.last!!.viewport!!.y == 18f)
    row.y -= 9f
    rows.sync(decor,list,sample,false,true)
    rows.draw(row,canvas)
    check(row.invalidations == 2 && LiquidGlassDrawable.last!!.viewport!!.y == 9f)
    row.isPressed = true
    rows.sync(decor,list,sample,false,true)
    rows.draw(row,canvas)
    check(row.invalidations == 3 && canvas.lines.size == 2)
    row.isPressed = false
    rows.sync(decor,list,sample,false,true)
    val other = decor.add(ListView())
    row.parent = other
    rows.draw(row,canvas)
    check(canvas.lines.size == 2)
    rows.sync(decor,other,sample,false,true)
    check(row.invalidations == 5)
    row.parent = list
    rows.sync(decor,list,null,true,false)
    rows.draw(row,canvas)
    check(canvas.lines.size == 3)
    rows.clear()
    rows.clear()
    rows.draw(row,canvas)
    check(row.invalidations == 7 && canvas.lines.size == 3)
    println("Home rows: stable frames, motion, pressed, recycling, page change and cleanup passed")
}
