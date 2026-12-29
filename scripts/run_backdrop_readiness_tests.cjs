const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const {spawnSync} = require('node:child_process');
const root = path.resolve(__dirname, '..');
const harness = fs.readFileSync(path.join(__dirname, 'run_global_menu_sidebar_tests.cjs'), 'utf8');
eval(harness.slice(harness.indexOf('const cache ='), harness.indexOf('const source =')).replaceAll('const ', 'var '));
const source = fs.readFileSync(path.join(root, 'app/src/main/java/com/aeonlab/toolkit/ui/miuix/liquid/LiquidGlassCardDrawable.kt'), 'utf8');
const start = source.indexOf('    private fun isWallpaperReady(');
const end = source.indexOf('    private fun containsAnchoredWallpaper(', start);
if (start < 0 || end < 0) throw Error('Production methods missing');
let methods = source.slice(start, end);
if (process.argv.includes('--mutate-ready')) methods = methods.replace('size[0] > 0', 'true');
if (process.argv.includes('--mutate-geometry')) methods = methods.replace('31 * size[0] + size[1]', '0');
const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'backdrop-ready-'));
fs.writeFileSync(path.join(dir, 'Ready.kt'), `
open class Drawable
class Bitmap(var isRecycled: Boolean = false)
class ScreenAnchoredBitmapDrawable(var w: Int, var h: Int): Drawable() {
 val bitmap = Bitmap()
 fun anchorDims() = intArrayOf(w,h)
 fun sourceBitmap() = bitmap
}
class LayerDrawable(vararg val layers: Drawable): Drawable() {
 val numberOfLayers get() = layers.size
 fun getDrawable(i: Int) = layers[i]
}
${methods}
fun main() {
 var checks=0
 fun expect(v: Boolean) { checks++; check(v) { "readiness check $checks failed" } }
 val image = ScreenAnchoredBitmapDrawable(0,2000)
 expect(!isWallpaperReady(image))
 image.w=1000
 expect(isWallpaperReady(image))
 val initial = wallpaperGeometryToken(image)
 image.h=2100
 expect(wallpaperGeometryToken(image)!=initial)
 val layered = LayerDrawable(Drawable(), LayerDrawable(image))
 expect(isWallpaperReady(layered))
 val old = wallpaperGeometryToken(layered)
 image.w=1100
 expect(wallpaperGeometryToken(layered)!=old)
 image.bitmap.isRecycled=true
 expect(!isWallpaperReady(image))
 expect(!isWallpaperReady(layered))
 image.bitmap.isRecycled=false
 image.h=0
 expect(!isWallpaperReady(layered))
 image.h=2200
 expect(isWallpaperReady(layered))
 expect(isWallpaperReady(Drawable()))
 println("Backdrop readiness: $checks production-method checks passed")
}
`);
function run(args) {
 const r=spawnSync('java',args,{cwd:root,encoding:'utf8',timeout:60000});
 process.stdout.write(r.stdout||''); process.stderr.write(r.stderr||'');
 if(r.error || r.status!==0) throw r.error || Error('JVM test failed: '+r.status);
}
const jarPath=path.join(dir,'ready.jar');
run(['-Xmx256m','-cp',compiler.join(path.delimiter),'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler','-no-stdlib','-no-reflect','-classpath',stdlib,'-d',jarPath,path.join(dir,'Ready.kt')]);
run(['-cp',[jarPath,stdlib].join(path.delimiter),'ReadyKt']);
