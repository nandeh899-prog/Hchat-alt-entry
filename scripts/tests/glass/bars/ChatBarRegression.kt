package com.aeonlab.toolkit.hooks.items.messagebubble

import android.content.SharedPreferences
import android.graphics.drawable.Drawable
import android.view.ViewGroup
import android.widget.*
import com.aeonlab.toolkit.ui.miuix.liquid.LiquidGlassDrawable

private class ChattingUILayout:ViewGroup()
private class ChattingScrollLayout:ViewGroup()
private class ChattingContent:ViewGroup()
private class ActionBarContainer:ViewGroup()
private class Toolbar:ViewGroup()

fun main() {
    var checks=0
    fun expect(ok:Boolean) { check(ok) { "case ${checks+1}" }; checks++ }
    val home=ViewGroup()
    val outside=home.add(ActionBarContainer()).add(Toolbar())
    val chat=home.add(ChattingUILayout())
    val scroll=chat.add(ViewGroup()).add(ChattingScrollLayout())
    val footer=scroll.add(ViewGroup())
    expect(ChatBarTargets.chat(footer) == null)
    scroll.add(ChattingContent())
    expect(ChatBarTargets.chat(footer)===chat)
    expect(ChatBarTargets.top(chat) == null)
    val bar=chat.add(ActionBarContainer())
    val title=bar.add(Toolbar())
    expect(ChatBarTargets.top(chat)===title)
    bar.add(Toolbar())
    expect(ChatBarTargets.top(chat) == null)
    bar.children.removeAt(1)
    fun row()=footer.add(LinearLayout()).apply {
        add(ImageButton()); add(ViewGroup()).add(EditText()); add(Button())
    }
    val input=row()
    expect(ChatBarTargets.bottom(footer)===input)
    row()
    expect(ChatBarTargets.bottom(footer) == null)
    footer.children.removeAt(1)
    val old=Drawable()
    title.background=old
    title.setPaddingRelative(7,8,9,10)
    val p=SharedPreferences()
    val runtime=ChatBarRuntime(p) { msg,t -> throw AssertionError(msg,t) }
    runtime.attach(footer); runtime.attach(footer)
    expect(footer.pending.size==1)
    footer.flush()
    expect(title.background===old)
    p["chatTop"]=true
    expect(title.background===old)
    p["enabled"]=true
    expect(title.background is LiquidGlassDrawable)
    expect(input.background == null)
    expect(outside.background == null)
    expect(title.isPaddingRelative && title.paddingStart==7 && title.paddingEnd==9)
    p["chatBottom"]=true
    expect(input.background is LiquidGlassDrawable)
    p["round"]=true
    expect((input.background as LiquidGlassDrawable).style.topLeftRadiusDp==20f)
    p["chatTop"]=false
    expect(title.background===old && title.paddingTop==8 && title.paddingBottom==10)
    expect(input.background is LiquidGlassDrawable)
    val native=Drawable()
    input.background=native
    p["enabled"]=false
    expect(input.background===native)
    expect(input.listeners.isEmpty() && title.listeners.isEmpty())
    input.background=Drawable(true)
    p["enabled"]=true
    expect(input.background?.isStateful==true)
    p["chatTop"]=true
    footer.detach()
    expect(title.background===old && footer.listeners.isEmpty())
    footer.isAttachedToWindow=true
    runtime.attach(footer); footer.detach()
    expect(footer.pending.isEmpty())
    footer.isAttachedToWindow=true
    runtime.attach(footer); footer.flush()
    expect(title.background is LiquidGlassDrawable)
    runtime.close()
    expect(title.background===old && p.listeners.isEmpty() && footer.listeners.isEmpty())
    println("Chat bars: $checks checks passed")
}
