const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const {spawnSync} = require('node:child_process');
const root = path.resolve(__dirname, '..');
const harness = fs.readFileSync(path.join(__dirname, 'run_global_menu_sidebar_tests.cjs'), 'utf8');
eval(harness.slice(harness.indexOf('const cache ='), harness.indexOf('const source =')).replaceAll('const ', 'var '));
const source = fs.readFileSync(path.join(root, 'app/src/main/java/com/aeonlab/toolkit/ui/miuix/liquid/LiquidGlassCardDrawable.kt'), 'utf8');
const begin = source.indexOf('    private fun scheduleBackdropRetry(');
const end = source.indexOf('        lastBackdropToken =', begin);
if (begin < 0 || end < 0) throw Error('Missing production retry prelude');
let methods = source.slice(begin, end) + '    }\n';
if (process.argv.includes('--mutate-budget')) methods = methods.replace('pendingBackdropRetries < 6', 'true');
if (process.argv.includes('--mutate-source')) methods = methods.replace('resolveBackdropSourceLazily(hostView) ?: run {\n            scheduleBackdropRetry(hostView)', 'resolveBackdropSourceLazily(hostView) ?: run {\n            hasVisualBackdrop = false');
if (process.argv.includes('--mutate-reset')) methods = methods.replace('pendingBackdropRetries = 0', 'Unit');
const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'backdrop-draw-retry-'));
fs.writeFileSync(path.join(dir, 'Retry.kt'), `
import java.lang.ref.WeakReference
class View(var isAttachedToWindow: Boolean = true) {
 val delays = ArrayList<Long>()
 fun postInvalidateDelayed(delay: Long) { delays.add(delay) }
}
class Canvas
class RectF
class LiquidGlassCardStyle(val blurRadiusDp: Int = 12, val isDark: Boolean = false)
object SharedBackdropBlurCache {
 var ready = false
 var calls = 0
 fun getBlurredSnapshot(sourceView: View, blurRadiusDp: Int, isDark: Boolean, density: Float): Any? {
  calls++
  return if (ready) Any() else null
 }
}
class Subject(host: View) {
 val hostViewRef = WeakReference(host)
 var hasVisualBackdrop = true
 var pendingBackdropRetries = 0
 val density = 1f
 var source: View? = null
 fun resolveBackdropSourceLazily(hostView: View) = source
 ${methods}
 fun draw() = drawBackdropWithOptionalLens(Canvas(), LiquidGlassCardStyle(), RectF(), 0f, 0f, 0f)
}
fun main() {
 var checks = 0
 fun expect(v: Boolean, label: String) { checks++; check(v) { "draw retry check $checks failed: $label" } }
 val host = View()
 val s = Subject(host)
 s.draw()
 expect(host.delays.size == 1 && !s.hasVisualBackdrop, "missing source schedules retry")
 expect(s.pendingBackdropRetries == 1, "missing source consumes shared budget")
 s.source = View(false)
 s.draw()
 expect(host.delays.size == 2, "detached source schedules retry")
 expect(SharedBackdropBlurCache.calls == 0, "detached source never sampled")
 s.source!!.isAttachedToWindow = true
 s.draw()
 expect(host.delays.size == 3 && SharedBackdropBlurCache.calls == 1, "unready snapshot schedules retry")
 repeat(20) { s.draw() }
 expect(host.delays.size == 6 && s.pendingBackdropRetries == 6, "all failures share bounded budget")
 expect(host.delays.all { it == 80L }, "retry interval")
 SharedBackdropBlurCache.ready = true
 s.draw()
 expect(s.hasVisualBackdrop && s.pendingBackdropRetries == 0, "successful sample resets budget")
 SharedBackdropBlurCache.ready = false
 s.draw()
 expect(host.delays.size == 7 && s.pendingBackdropRetries == 1, "later failure gets fresh budget")
 host.isAttachedToWindow = false
 val count = SharedBackdropBlurCache.calls
 s.draw()
 expect(host.delays.size == 7 && SharedBackdropBlurCache.calls == count, "detached host does no work")
 host.isAttachedToWindow = true
 s.source = null
 s.draw()
 expect(host.delays.size == 8 && s.pendingBackdropRetries == 2, "source loss reuses budget")
 println("Backdrop draw retry: $checks production-prelude checks passed")
}
`);
function run(args) {
 const r = spawnSync('java', args, {cwd:root, encoding:'utf8', timeout:60000});
 process.stdout.write(r.stdout || ''); process.stderr.write(r.stderr || '');
 if (r.error || r.status !== 0) throw r.error || Error('JVM test failed: '+r.status);
}
const artifactPath = path.join(dir, 'retry.jar');
run(['-Xmx256m','-cp',compiler.join(path.delimiter),'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler','-no-stdlib','-no-reflect','-classpath',stdlib,'-d',artifactPath,path.join(dir,'Retry.kt')]);
run(['-cp',[artifactPath,stdlib].join(path.delimiter),'RetryKt']);
