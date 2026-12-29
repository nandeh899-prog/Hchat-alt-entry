#!/usr/bin/env bash
cd "$(dirname "$0")/.." || exit 1
K=${KOTLIN_LIB:-/root/work/kotlinlib}
B=app/src/main/java/com/aeonlab/toolkit
P=$B/hooks/items/conversationtabs
T=scripts/tests/glass
tmp=$(mktemp -d) || exit 1
trap 'rm -rf "$tmp"' EXIT
sed 's/^class Bitmap$/class Bitmap { enum class Config { HARDWARE, ARGB_8888 }; var config=Config.ARGB_8888; var isRecycled=false; var generationId=1 }/' "$T/bars/Graphics.kt" > "$tmp/Graphics.kt"
sed '/^open class View {$/a\    val rootView:View get() = parent?.rootView ?: this; fun invalidate() { invalidations++ }; fun getLocationInWindow(out:IntArray) { out[0]=x.toInt(); out[1]=y.toInt() }; var scrollX=0; var invalidations=0; fun postInvalidateOnAnimation() { invalidations++ }' "$T/bars/Views.kt" > "$tmp/Views.kt"
sed 's/^class LiquidGlassDrawable(/internal class LiquidGlassDrawable(/; s/ = null):Drawable()$/ = null,val viewport:BackdropViewport? = null):Drawable() { companion object { var last:LiquidGlassDrawable? = null }; override fun draw(canvas:android.graphics.Canvas) { last=this } }/' "$T/bars/GlassStub.kt" > "$tmp/GlassStub.kt"
java -cp "$K/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect \
  -cp "$K/kotlin-stdlib-2.4.0.jar" "$B/ui/miuix/liquid/BackdropViewport.kt" \
  "$P"/Home{CardRows,GlassCard,GlassRuntime,SampleCache,Wallpaper,PageTargets,RowPolicy}.kt "$T"/{BackdropViewport,HomeSampleCache}Regression.kt \
  "$T"/home/*.kt "$T"/bars/{Configuration,Preferences,Drawable,Widgets}.kt "$tmp"/*.kt -d "$tmp/tests.jar" || exit 1
for test in ui.miuix.liquid.BackdropViewportRegressionKt hooks.items.conversationtabs.{HomeSampleCacheRegressionKt,HomeIntegrationKt}; do
    java -cp "$tmp/tests.jar:$K/*" "com.aeonlab.toolkit.$test" || exit 1
done
