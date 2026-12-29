package com.aeonlab.toolkit.hooks.items.conversationtabs
import android.graphics.*
import android.view.View
import com.aeonlab.toolkit.hooks.items.chatmenulayout.*
import com.aeonlab.toolkit.ui.miuix.liquid.LiquidGlassDrawable

fun main() {
    testTargets()
    testRows()
    testLifecycle()
    val decor = View().apply { width=1080; height=2400 }
    val home = HomeWallpaper()
    val source = Source(Bitmap(),1080,2400)
    val queue = MenuWallpaper.pending
    check(home.resolve(decor,true) == null)
    MenuWallpaper.current = source
    repeat(120) { check(home.resolve(decor,true) == null) }
    check(queue.size == 1)
    val sample = Bitmap()
    queue.removeAt(0)(decor,sample)
    check(decor.invalidations == 1)
    repeat(120) { check(home.resolve(decor,true) === sample) }
    check(queue.isEmpty())
    val canvas = Canvas()
    val card = HomeGlassCard(2f,false,true,sample)
    card.draw(canvas,1080,150,0f,-12f,1080,2400)
    val drawn = LiquidGlassDrawable.last!!
    check(drawn.staticBackdrop === sample)
    check(drawn.style.glassEnabled && drawn.style.dispersion && drawn.style.refractionDp > 0)
    check(drawn.bounds == Rect(8,4,1072,146))
    check(drawn.viewport!!.x == 8f && drawn.viewport.y == -8f)
    check(canvas.depth == 0 && canvas.lines.size == 1)
    card.draw(canvas,1080,150,0f,138f,1080,2400)
    check(drawn.viewport.y == 142f && LiquidGlassDrawable.last === drawn)
    val fallback = HomeGlassCard(2f,true,false,null)
    fallback.draw(canvas,1080,150,0f,138f,1080,2400)
    val plain = LiquidGlassDrawable.last!!
    check(!plain.style.glassEnabled && plain.style.isDark && plain.style.midSurfaceColor ushr 24 > 0)
    sample.isRecycled = true
    card.draw(canvas,1080,150,0f,138f,1080,2400)
    check(LiquidGlassDrawable.last === plain && canvas.depth == 0)
    check(home.resolve(decor,true) == null)
    source.image.generationId++
    queue.removeAt(0)(decor,Bitmap())
    check(decor.invalidations == 1)
    check(home.resolve(decor,true) == null)
    home.resolve(decor,false)
    queue.removeAt(0)(decor,Bitmap())
    check(decor.invalidations == 1)
    home.resolve(decor,true)
    decor.width = 900
    queue.removeAt(0)(decor,Bitmap())
    check(decor.invalidations == 1)
    check(home.resolve(decor,true) == null && queue.isEmpty())
    source.w = 900
    home.resolve(decor,true)
    home.clear()
    queue.removeAt(0)(decor,Bitmap())
    check(decor.invalidations == 1)
    println("Home integration: sampled/fallback drawing, scrolling, async invalidation and disposal passed")
}
