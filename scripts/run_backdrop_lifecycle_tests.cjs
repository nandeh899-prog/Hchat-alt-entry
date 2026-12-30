const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const {spawnSync} = require('node:child_process');
const root = path.resolve(__dirname, '..');
const harness = fs.readFileSync(path.join(__dirname, 'run_global_menu_sidebar_tests.cjs'), 'utf8');
eval(harness.slice(harness.indexOf('const cache ='), harness.indexOf('const source =')).replaceAll('const ', 'var '));
const liquid = fs.readFileSync(path.join(root, 'app/src/main/java/com/aeonlab/toolkit/ui/miuix/liquid/LiquidGlassCardDrawable.kt'), 'utf8');
const pager = fs.readFileSync(path.join(root, 'app/src/main/java/com/aeonlab/toolkit/hooks/items/theme/PagerStripWallpaperDrawable.kt'), 'utf8');
function block(source, signature) {
  const start = source.indexOf(signature);
  if (start < 0) throw Error('Missing production signature: ' + signature);
  const brace = source.indexOf('{', start);
  let depth = 1, end = brace + 1;
  while (depth && end < source.length) {
    const c = source[end++];
    if (c === '{') depth++;
    if (c === '}') depth--;
  }
  if (depth) throw Error('Unbalanced production block');
  return source.slice(start, end);
}
const pagerStart = pager.indexOf('    private var contentRevision =');
const pagerEnd = pager.indexOf('    override fun draw(', pagerStart);
if (pagerStart < 0 || pagerEnd < 0) throw Error('Pager production state missing');
let pagerState = pager.slice(pagerStart, pagerEnd);
const retryStart = liquid.indexOf('        if (blurredSnap == null) {');
const retryEnd = liquid.indexOf('        LiquidGlassScrollTracker.track(', retryStart);
if (retryStart < 0 || retryEnd < 0) throw Error('Retry production state missing');
let retryState = liquid.slice(retryStart, retryEnd);
let retryMethod = block(liquid, "    private fun scheduleBackdropRetry(");
let moved = block(liquid, '    internal fun invalidateIfMoved(');
if (process.argv.includes('--mutate-token')) {
  pagerState = pagerState.replace(/internal fun backdropToken\(\): Int =[^\n]+/, 'internal fun backdropToken(): Int = 0');
}
if (process.argv.includes('--mutate-retry')) {
  if (!retryMethod.includes("pendingBackdropRetries < 6")) throw Error("Retry mutation did not match");
  retryMethod = retryMethod.replace("pendingBackdropRetries < 6", "pendingBackdropRetries < 60");
}
if (process.argv.includes('--mutate-invalidate')) {
  moved = moved.replace('if (backdropToken != lastBackdropToken)', 'if (false)');
}
const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'backdrop-lifecycle-'));
const fixture = path.join(dir, 'Lifecycle.kt');
fs.writeFileSync(fixture, `
class Rect
class Bitmap
open class View {
 var background: Any? = null
 var isAttachedToWindow = true
 var isShown = true
 var width = 1000
 var height = 2000
 var scrollX = 0
 var x = 0
 var y = 0
 var visible = true
 var invalidations = 0
 val delays = ArrayList<Long>()
 fun invalidate() { invalidations++ }
 fun postInvalidateDelayed(ms: Long) { delays.add(ms) }
 fun getGlobalVisibleRect(rect: Rect) = visible
 fun getLocationInWindow(out: IntArray) { out[0] = x; out[1] = y }
}
class PagerStripWallpaperDrawable(val host: View) {
 val slots = arrayOfNulls<Bitmap>(8)
 val overlays = IntArray(8)
 var invalidations = 0
 fun invalidateSelf() { invalidations++ }
 ${pagerState}
}
class Style(var glassEnabled: Boolean = true)
class Subject(val source: View) {
 var lastStyle = Style()
 var hasVisualBackdrop = false
 var pendingBackdropRetries = 0
 var lastBackdropToken = Int.MIN_VALUE
 var lastDrawnRelX = 0
 var lastDrawnRelY = 0
 var lastInvalidatedRelX = 0
 var lastInvalidatedRelY = 0
 val visibleRect = Rect()
 val checkHostLoc = IntArray(2)
 val checkSourceLoc = IntArray(2)
 fun resolveBackdropSourceLazily(host: View): View? = source
 fun sample(hostView: View, blurredSnap: Any?) {
   val sourceView = source
   ${retryState}
 }
 ${retryMethod}
 ${moved}
}
fun main() {
 var checks = 0
 fun expect(v: Boolean) { checks++; check(v) { "lifecycle check $checks failed" } }
 val source = View()
 val p = PagerStripWallpaperDrawable(source)
 source.background = p
 val initial = p.backdropToken()
 val image = Bitmap()
 p.setSlot(0, image)
 expect(p.backdropToken() != initial)
 val token = p.backdropToken()
 val writes = p.invalidations
 p.setSlot(0, image)
 expect(p.backdropToken() == token && p.invalidations == writes)
 p.setSlot(-1, Bitmap())
 p.setSlot(8, Bitmap())
 expect(p.backdropToken() == token && p.invalidations == writes)
 p.setSlot(0, image, 17)
 expect(p.backdropToken() != token)
 val overlayToken = p.backdropToken()
 source.scrollX = 1000
 expect(p.backdropToken() != overlayToken)
 val scrollToken = p.backdropToken()
 source.width = 900
 expect(p.backdropToken() != scrollToken)
 val widthToken = p.backdropToken()
 p.clearSlots()
 expect(p.backdropToken() != widthToken && p.filledCount() == 0)
 val host = View()
 val s = Subject(source)
 repeat(20) { s.sample(host, null) }
 expect(host.delays.size == 6 && host.delays.all { it == 80L })
 expect(s.pendingBackdropRetries == 6 && !s.hasVisualBackdrop)
 s.sample(host, Any())
 expect(s.pendingBackdropRetries == 0 && s.hasVisualBackdrop)
 expect(s.lastBackdropToken == p.backdropToken())
 expect(!s.invalidateIfMoved(host) && host.invalidations == 0)
 source.scrollX += 1000
 expect(s.invalidateIfMoved(host) && host.invalidations == 1)
 expect(!s.invalidateIfMoved(host) && host.invalidations == 1)
 s.sample(host, Any())
 p.setSlot(1, Bitmap())
 expect(s.invalidateIfMoved(host) && host.invalidations == 2)
 expect(!s.invalidateIfMoved(host))
 host.x = 12
 expect(s.invalidateIfMoved(host))
 expect(!s.invalidateIfMoved(host))
 s.hasVisualBackdrop = false
 p.setSlot(2, Bitmap())
 expect(!s.invalidateIfMoved(host))
 s.hasVisualBackdrop = true
 host.isShown = false
 expect(!s.invalidateIfMoved(host))
 host.isShown = true
 host.isAttachedToWindow = false
 expect(!s.invalidateIfMoved(host))
 host.isAttachedToWindow = true
 s.lastStyle.glassEnabled = false
 expect(!s.invalidateIfMoved(host))
 s.lastStyle.glassEnabled = true
 host.visible = false
 expect(!s.invalidateIfMoved(host))
 host.visible = true
 source.isAttachedToWindow = false
 expect(!s.invalidateIfMoved(host))
 source.isAttachedToWindow = true
 s.sample(host, null)
 expect(s.pendingBackdropRetries == 1 && host.delays.size == 7)
 println("Backdrop lifecycle: $checks production-code state checks passed")
}
`);
function run(args) {
  const result = spawnSync('java', args, {cwd: root, encoding: 'utf8', timeout: 60000, stdin: 'ignore'});
  process.stdout.write(result.stdout || '');
  process.stderr.write(result.stderr || '');
  if (result.error || result.status !== 0) throw result.error || Error('JVM lifecycle test failed: ' + result.status);
}
const artifactPath = path.join(dir, 'lifecycle.jar');
run(['-Xmx256m', '-cp', compiler.join(path.delimiter), 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler', '-no-stdlib', '-no-reflect', '-classpath', stdlib, '-d', artifactPath, fixture]);
run(['-cp', [artifactPath, stdlib].join(path.delimiter), 'LifecycleKt']);
