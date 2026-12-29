package com.aeonlab.toolkit.hooks.items.chatmenulayout

import android.graphics.Bitmap
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.aeonlab.toolkit.ui.miuix.liquid.LiquidGlassDrawable

internal object MenuWallpaper {
    val pending = mutableListOf<(View, Bitmap) -> Unit>()
    fun request(card: View, callback: (View, Bitmap) -> Unit) {
        check(card.isAttachedToWindow)
        pending.add(callback)
    }
}

fun main() {
    val card = ViewGroup()
    val original = Drawable()
    card.background = original
    card.setPaddingRelative(7,8,9,10)
    val row = card.add(ViewGroup())
    val black = ColorDrawable(0xff111111.toInt())
    row.background = black
    row.setPadding(1,2,3,4)
    val other = card.add(ViewGroup())
    val state = Drawable(true)
    other.background = state
    val divider = card.add(ViewGroup())
    divider.background = black
    val cells = listOf(row.add(TextView()), other.add(TextView()))
    var enabled = true
    fun applyMenu() = MenuGlass.apply(card, cells, false) { enabled }
    val pending = MenuWallpaper.pending
    applyMenu()
    val first = card.background as LiquidGlassDrawable
    check(!first.style.glassEnabled)
    check((row.background as ColorDrawable).color == 0)
    check(other.background === state && divider.background === black)
    check(card.isPaddingRelative && card.paddingStart == 7 && row.paddingBottom == 4)
    repeat(20) { applyMenu() }
    check(pending.size == 1 && card.listeners.size == 1)
    val stale = pending.removeAt(0)
    card.detach()
    check(card.background === original && row.background === black && card.listeners.isEmpty())
    card.attach()
    applyMenu()
    val second = card.background
    stale(card, Bitmap())
    check(card.background === second)
    val bitmap = Bitmap()
    pending.removeAt(0)(card, bitmap)
    val effect = card.background as LiquidGlassDrawable
    check(effect.staticBackdrop === bitmap && effect.style.glassEnabled)
    check(effect.style.refractionDp > 0 && effect.style.dispersion)
    val external = Drawable()
    row.background = external
    card.detach()
    check(card.background === original && row.background === external)
    card.attach()
    applyMenu()
    enabled = false
    val fallback = card.background
    pending.removeAt(0)(card, Bitmap())
    check(card.background === fallback)
    card.detach()
    card.attach()
    applyMenu()
    check(pending.isEmpty())
    card.detach()
    card.attach()
    enabled = true
    applyMenu()
    card.background = external
    pending.removeAt(0)(card, Bitmap())
    card.detach()
    check(card.background === external && card.listeners.isEmpty())
    println("Menu surface: lifecycle, ownership and asynchronous callback checks passed")
}
