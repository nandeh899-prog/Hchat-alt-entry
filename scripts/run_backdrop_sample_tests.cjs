const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const {spawnSync} = require('node:child_process');
const root = path.resolve(__dirname, '..');
const harness = fs.readFileSync(path.join(__dirname, 'run_global_menu_sidebar_tests.cjs'), 'utf8');
eval(harness.slice(harness.indexOf('const cache ='), harness.indexOf('const source =')).replaceAll('const ', 'var '));
const source = fs.readFileSync(path.join(root, 'app/src/main/java/com/aeonlab/toolkit/hooks/items/theme/ScreenAnchoredBitmapDrawable.kt'), 'utf8');
const start = source.indexOf('    internal fun drawBackdropSample(');
const end = source.indexOf('    internal fun drawListSlice(', start);
if (start < 0 || end < 0) throw new Error('Missing production method');
let method = source.slice(start, end);
if (process.argv.includes('--mutate-offset')) method = method.replace('-windowY.toFloat()', 'windowY.toFloat()');
if (process.argv.includes('--mutate-restore')) method = method.replace('canvas.restoreToCount(saved)', 'Unit');
const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'backdrop-sample-'));
const fixture = path.join(dir, 'Sample.kt');
fs.writeFileSync(fixture, `
import kotlin.math.abs
class Bitmap(var isRecycled: Boolean = false)
class Paint
class Matrix(val sx: Float = 2f, val sy: Float = 2f, val dx: Float = 10f, val dy: Float = 20f)
data class State(val sx: Float, val sy: Float, val tx: Float, val ty: Float)
class Canvas(var sx: Float, var sy: Float, var tx: Float, var ty: Float) {
 val stack = ArrayList<State>()
 var result = floatArrayOf()
 var fail = false
 fun save(): Int { stack.add(State(sx, sy, tx, ty)); return stack.size }
 fun translate(x: Float, y: Float) { tx += sx*x; ty += sy*y }
 fun drawBitmap(b: Bitmap, m: Matrix, p: Paint) {
  if (fail) error("capture failure")
  result = floatArrayOf(sx*m.dx + tx, sy*m.dy + ty, sx*m.sx, sy*m.sy)
 }
 fun restoreToCount(saved: Int) {
  val s = stack[saved-1]; sx=s.sx; sy=s.sy; tx=s.tx; ty=s.ty
  while (stack.size >= saved) stack.removeAt(stack.lastIndex)
 }
}
class Subject(var anchorWidth: Int = 1000, var anchorHeight: Int = 2000) {
 val bitmap = Bitmap()
 val matrix = Matrix()
 val paint = Paint()
 ${method}
}
fun main() {
 var checks = 0
 fun expect(v: Boolean) { checks++; check(v) { "sample check $checks failed" } }
 val subject = Subject()
 fun scenario(sx: Float, sy: Float, wallX: Int, wallY: Int, srcX: Int, srcY: Int) {
  val c = Canvas(sx, sy, sx*(wallX-srcX), sy*(wallY-srcY))
  val before = State(c.sx,c.sy,c.tx,c.ty)
  expect(subject.drawBackdropSample(c, wallX, wallY))
  val expected = floatArrayOf(sx*(10-srcX), sy*(20-srcY), sx*2, sy*2)
  expect(c.result.zip(expected.toList()).all { abs(it.first-it.second)<0.001f })
  expect(State(c.sx,c.sy,c.tx,c.ty)==before && c.stack.isEmpty())
 }
 scenario(0.25f,0.25f,0,0,0,0)
 scenario(0.25f,0.25f,40,300,10,100)
 scenario(0.2f,0.3f,-100,-200,20,-50)
 scenario(1f,1f,300,700,100,200)
 subject.anchorWidth=0
 expect(!subject.drawBackdropSample(Canvas(1f,1f,0f,0f),0,0))
 subject.anchorWidth=1000
 subject.bitmap.isRecycled=true
 expect(!subject.drawBackdropSample(Canvas(1f,1f,0f,0f),0,0))
 subject.bitmap.isRecycled=false
 val c = Canvas(0.25f,0.25f,5f,8f).apply { fail=true }
 expect(runCatching { subject.drawBackdropSample(c,20,80) }.isFailure)
 expect(c.tx==5f && c.ty==8f && c.stack.isEmpty())
 println("Backdrop sample: $checks production-method checks passed")
}
`);
function run(args) {
 const r = spawnSync('java', args, {cwd: root, encoding: 'utf8', timeout: 60000});
 process.stdout.write(r.stdout || '');
 process.stderr.write(r.stderr || '');
 if (r.error || r.status !== 0) throw r.error || new Error('JVM check failed: ' + r.status);
}
const artifact = path.join(dir, 'sample.jar');
run(['-Xmx256m','-cp',compiler.join(path.delimiter),'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler','-no-stdlib','-no-reflect','-classpath',stdlib,'-d',artifact,fixture]);
run(['-cp',[artifact,stdlib].join(path.delimiter),'SampleKt']);
