const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const {spawnSync} = require('node:child_process');
const root = path.resolve(__dirname, '..');
const harness = fs.readFileSync(path.join(__dirname, 'run_global_menu_sidebar_tests.cjs'), 'utf8');
eval(harness.slice(harness.indexOf('const cache ='), harness.indexOf('const source =')).replaceAll('const ', 'var '));
const source = fs.readFileSync(path.join(root, 'app/src/main/java/com/aeonlab/toolkit/ui/miuix/liquid/LiquidGlassCardDrawable.kt'), 'utf8');
const start = source.indexOf('    private fun resolveWallpaperViewCached(');
const end = source.indexOf('    /**', start);
if (start < 0 || end < 0) throw Error('Production probe missing');
let method = source.slice(start, end);
if (process.argv.includes('--mutate-negative')) method = method.replace('val cached = entry.wallpaperRef?.get()', 'val cached = entry.wallpaperRef?.get()\n            if (cached == null) return null');
if (process.argv.includes('--mutate-pager')) method = method.replace('if (sourceView.background is PagerStripWallpaperDrawable) return sourceView', 'Unit');
const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'backdrop-probe-'));
fs.writeFileSync(path.join(dir, 'Probe.kt'), `
import java.lang.ref.WeakReference
import java.util.WeakHashMap
open class View {
 companion object { const val VISIBLE = 0 }
 var background: Any? = null
 var isAttachedToWindow = true
 var visibility = VISIBLE
}
class ViewGroup(var childCount: Int = 0): View()
class PagerStripWallpaperDrawable
object SystemClock { var now = 0L; fun uptimeMillis() = now }
class WallpaperProbeEntry(
 var checkedAtMs: Long, var childCount: Int, var width: Int, var height: Int,
 var wallpaperRef: WeakReference<View>?
)
class Subject {
 val WALLPAPER_PROBE_TTL_MS = 1800L
 val wallpaperProbeCache = WeakHashMap<View, WallpaperProbeEntry>()
 var found: View? = null
 var probes = 0
 fun findWallpaperView(source: View): View? { probes++; return found }
 ${method}
 fun resolve(source: View, w: Int = 1000, h: Int = 2000) = resolveWallpaperViewCached(source,w,h)
}
fun main() {
 var checks = 0
 fun expect(v: Boolean) { checks++; check(v) { "probe check $checks failed" } }
 val s = Subject()
 val root = ViewGroup()
 expect(s.resolve(root) == null)
 val image = View()
 s.found = image
 SystemClock.now = 80
 expect(s.resolve(root) === image)
 val count = s.probes
 SystemClock.now = 160
 expect(s.resolve(root) === image && s.probes == count)
 image.isAttachedToWindow = false
 val replacement = View()
 s.found = replacement
 expect(s.resolve(root) === replacement)
 replacement.visibility = 8
 val next = View()
 s.found = next
 expect(s.resolve(root) === next)
 root.childCount++
 val before = s.probes
 expect(s.resolve(root) === next && s.probes == before+1)
 val beforeSize = s.probes
 expect(s.resolve(root,900) === next && s.probes == beforeSize+1)
 SystemClock.now += 2000
 val beforeTtl = s.probes
 expect(s.resolve(root,900) === next && s.probes == beforeTtl+1)
 root.background = PagerStripWallpaperDrawable()
 val beforePager = s.probes
 expect(s.resolve(root,900) === root)
 expect(s.probes == beforePager)
 root.background = null
 expect(s.resolve(root,900) === next)
 println("Backdrop probe retry: $checks production-method checks passed")
}
`);
function run(args) {
 const r = spawnSync('java', args, {cwd:root, encoding:'utf8', timeout:60000});
 process.stdout.write(r.stdout || ''); process.stderr.write(r.stderr || '');
 if(r.error || r.status !== 0) throw r.error || Error('JVM test failed: '+r.status);
}
const artifactPath = path.join(dir,'probe.jar');
run(['-Xmx256m','-cp',compiler.join(path.delimiter),'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler','-no-stdlib','-no-reflect','-classpath',stdlib,'-d',artifactPath,path.join(dir,'Probe.kt')]);
run(['-cp',[artifactPath,stdlib].join(path.delimiter),'ProbeKt']);
