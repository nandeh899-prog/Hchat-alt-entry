package com.aeonlab.toolkit.ui.miuix.liquid
import android.graphics.Rect
import android.graphics.drawable.Drawable
class LiquidGlassDrawableStyle(
    val glassEnabled:Boolean,val isDark:Boolean,val blurRadiusDp:Int,val glassAlpha:Int,
    val refractionDp:Int,val dispersion:Boolean,val topLeftRadiusDp:Float,
    val topRightRadiusDp:Float,val bottomLeftRadiusDp:Float,val bottomRightRadiusDp:Float,
    val topSurfaceColor:Int,val midSurfaceColor:Int,val bottomSurfaceColor:Int,val borderWidthDp:Float=0.85f
)
class LiquidGlassDrawable(host:Any?,val style:LiquidGlassDrawableStyle,density:Float,val insetPx:Rect=Rect(0,0,0,0),val staticBackdrop:android.graphics.Bitmap? = null):Drawable()
