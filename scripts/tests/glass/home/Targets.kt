package com.aeonlab.toolkit.hooks.items.conversationtabs
import android.view.*
import android.widget.ListView
import com.tencent.mm.ui.base.*
private class RecyclerView: ViewGroup()
private class ChattingUILayout: ViewGroup()
fun testTargets() {
    val root = ViewGroup()
    val chat = root.add(ChattingUILayout())
    chat.add(MMViewPager()).add(ViewGroup())
    val pager = root.add(CustomViewPager())
    val pages = List(4) { i -> pager.add(ViewGroup()).apply { x = i * 600f } }
    check(HomePageTargets.find(root,true) === pager)
    for (i in 0..3) {
        pager.scrollX = i * 600
        val page = HomePageTargets.page(pager)!!
        check(page === pages[i])
        val list = page.add(if (i % 2 == 0) ListView().apply { count=3; headerViewsCount=1; footerViewsCount=1 } else RecyclerView())
        repeat(3) { list.add(ViewGroup()).add(View()) }
        check(HomePageTargets.find(page,false) === list)
        check(HomePageTargets.row(list,1,2f) === list.getChildAt(1))
        if (list is ListView) {
            check(HomePageTargets.row(list,0,2f) == null)
            check(HomePageTargets.row(list,2,2f) == null)
        }
        list.getChildAt(1).isPressed=true
        check(HomePageTargets.row(list,1,2f) == null)
        list.getChildAt(1).isPressed=false
        list.getChildAt(1).height=30
        check(HomePageTargets.row(list,1,2f) == null)
    }
    pager.scrollX=300
    check(HomePageTargets.page(pager) == null)
    pager.visibility=View.GONE
    check(HomePageTargets.find(root,true) == null)
    val alternate = root.add(MMViewPager())
    val visible = alternate.add(ViewGroup())
    check(HomePageTargets.find(root, true) === alternate)
    check(HomePageTargets.page(alternate) === visible)
    alternate.width = root.width / 2
    check(HomePageTargets.find(root, true) == null)
    println("Home page targets: simulated four pages, list types and exclusions passed")
}
