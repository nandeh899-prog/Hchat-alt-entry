package com.aeonlab.toolkit.hooks.items.conversationtabs
import android.app.Activity
import android.content.SharedPreferences
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.ListView
import com.aeonlab.toolkit.hooks.core.HookRegistry as registry
import com.tencent.mm.ui.base.CustomViewPager

fun testLifecycle() {
    val prefs = SharedPreferences()
    val activity = Activity()
    val decor = activity.window.decorView
    val tree = decor.viewTreeObserver
    val page = decor.add(CustomViewPager()).add(ViewGroup())
    val list = page.add(ListView()).apply { count=1 }
    val row = list.add(ViewGroup())
    row.add(View())
    val canvas = Canvas()
    val runtime = HomeGlassRuntime(prefs) { msg, cause -> throw AssertionError(msg,cause) }
    runtime.install(activity.javaClass.classLoader!!)
    registry.fire("onResume",activity)
    prefs["enabled"]=true
    check(tree.draws.isEmpty())
    prefs["wallpaper"]=false
    prefs["homeRows"]=true
    repeat(3) { registry.fire("onResume",activity); tree.frame() }
    check(tree.draws.size==1 && registry.callbacks.size==3)
    registry.fire("dispatchDraw",page,canvas)
    check(canvas.lines.isEmpty())
    registry.fire("dispatchDraw",row,canvas)
    check(canvas.lines.size==1)
    prefs["homeRows"]=false
    check(tree.draws.isEmpty() && registry.callbacks.size==2)
    prefs["homeRows"]=true
    tree.frame()
    registry.fire("onPause",activity)
    check(tree.draws.isEmpty() && registry.callbacks.size==2)
    registry.fire("onResume",activity)
    tree.frame()
    check(registry.callbacks.size==3)
    runtime.close()
    check(tree.draws.isEmpty() && registry.callbacks.isEmpty() && prefs.listeners.isEmpty())
    println("Home runtime: toggles, repeated resume, row scope, pause and disposal passed")
}
