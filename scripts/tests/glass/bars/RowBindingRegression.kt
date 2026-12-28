package com.aeonlab.toolkit.hooks.items.conversationtabs

import android.graphics.Canvas
import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import android.widget.ListView

fun testRowBinding() {
    var n = 0
    fun verify(ok: Boolean) { check(ok) { "Row binding failure ${n+1}" }; n++ }
    val root = ViewGroup()
    val p = root.context
    val list = ListView().apply {
        height=600; count=3; headerViewsCount=1; footerViewsCount=1
    }
    list.add(View())
    val row = list.add(View()).apply { y=120f }
    list.add(View()).y=240f
    var target: View = list
    val binding = HomeRowBinding(root) { target }
    verify(root.layouts.isEmpty() && list.overlay.isEmpty())
    p["homeRows"]=true
    root.flush()
    verify(list.overlay.isEmpty())
    p["enabled"]=true
    root.flush()
    val layer=list.overlay.single()
    repeat(120) { root.relayout(); list.relayout(); binding.run() }
    verify(list.overlay.single() === layer)
    verify(root.layouts.size==1 && list.layouts.size==1)
    verify(layer.bounds==Rect(0,0,600,600))
    fun draw()=Canvas().also { list.overlay.single().draw(it) }
    val c=draw()
    verify(c.depth==0 && c.clip==Rect(1,3,598,596))
    verify(c.lines.size==2)
    verify(c.lines.first()==listOf(8f,124f,592f,236f,28f,28f,1.6f))
    row.y=70f
    verify(draw().lines.first()[1]==74f)
    row.isPressed=true
    verify(draw().lines.isEmpty())
    row.isPressed=false
    row.alpha=.5f
    verify(draw().lines.isEmpty())
    row.alpha=1f
    row.scaleY=.9f
    verify(draw().lines.isEmpty())
    row.scaleY=1f
    list.isLayoutRequested=true
    verify(draw().lines.isEmpty())
    list.isLayoutRequested=false
    list.firstVisiblePosition=1
    verify(draw().lines.first()[1]==4f)
    list.height=540
    list.relayout()
    verify(layer.bounds.bottom==540)
    p["round"]=true
    p["round"]=true
    verify(root.pending.size==1)
    root.flush()
    verify(list.overlay.single() !== layer && draw().lines.first()[4]==40f)
    val next=ListView()
    target=next
    root.relayout()
    verify(list.overlay.isEmpty() && list.layouts.isEmpty())
    verify(next.overlay.size==1)
    target=ViewGroup()
    binding.run()
    verify(next.overlay.isEmpty() && next.layouts.isEmpty())
    target=list
    root.relayout()
    p["homeRows"]=false
    root.flush()
    verify(list.overlay.isEmpty() && list.layouts.isEmpty() && root.layouts.isEmpty())
    p["homeRows"]=true
    root.flush()
    p["round"]=false
    root.detach()
    verify(root.pending.isEmpty() && p.listeners.isEmpty() && list.overlay.isEmpty())
    root.attach()
    verify(list.overlay.size==1 && p.listeners.size==1)
    p["enabled"]=false
    root.flush()
    verify(list.overlay.isEmpty() && root.layouts.isEmpty())
    p["enabled"]=true
    root.flush()
    binding.close()
    binding.close()
    root.detach()
    root.attach()
    verify(root.listeners.isEmpty() && p.listeners.isEmpty() && list.overlay.isEmpty())
    println("Row binding and drawing: $n checks passed")
}
