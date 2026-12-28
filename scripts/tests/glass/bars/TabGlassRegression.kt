package com.aeonlab.toolkit.hooks.items.conversationtabs

import android.content.SharedPreferences
import android.graphics.drawable.ColorDrawable
import android.view.View
import com.aeonlab.toolkit.ui.miuix.liquid.LiquidGlassDrawable

fun main() {
    var checks = 0
    fun expect(value: Boolean) { checks++; check(value) { "tab glass check $checks" } }
    val sp = SharedPreferences()
    val view = View()
    view.setPaddingRelative(9, 3, 8, 4)
    val surface = TabGlassSurface(view, sp)
    fun color() = (view.background as ColorDrawable).color
    fun glass() = view.background as LiquidGlassDrawable
    expect(color() == 0xFFF7F7F7.toInt())
    expect(sp.listeners.size == 1)
    val first = view.background
    sp["homeTabs"] = true
    view.flush()
    expect(view.background === first)
    sp["enabled"] = true
    view.flush()
    expect(glass().style.topLeftRadiusDp == 14f)
    expect(!glass().style.glassEnabled)
    expect(!glass().style.isDark)
    expect(view.isPaddingRelative && view.paddingStart == 9 && view.paddingEnd == 8)
    expect(view.paddingTop == 3 && view.paddingBottom == 4)
    val effect = glass()
    repeat(120) { surface.refresh() }
    expect(glass() === effect)
    sp["chatTop"] = true
    expect(view.pending.isEmpty())
    sp["round"] = true
    sp["round"] = true
    expect(view.pending.size == 1)
    view.flush()
    expect(glass().style.topLeftRadiusDp == 20f)
    view.resources.configuration.uiMode = 32
    surface.refresh()
    expect(glass().style.isDark)
    sp["homeTabs"] = false
    view.flush()
    expect(color() == 0xFF191919.toInt())
    sp["homeTabs"] = true
    view.detach()
    expect(sp.listeners.isEmpty())
    expect(view.pending.isEmpty())
    view.isAttachedToWindow = true
    repeat(2) { surface.onViewAttachedToWindow(view) }
    expect(sp.listeners.size == 1)
    expect(glass().style.isDark)
    sp["enabled"] = false
    view.flush()
    expect(color() == 0xFF191919.toInt())
    sp["enabled"] = true
    view.flush()
    val theme = ColorDrawable(123)
    view.background = theme
    sp["enabled"] = false
    view.flush()
    repeat(120) { surface.refresh() }
    expect(view.background === theme)
    view.detach()
    expect(sp.listeners.isEmpty())
    println("Home tab glass: $checks checks passed")
}
