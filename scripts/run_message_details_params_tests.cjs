const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const {spawnSync} = require('node:child_process');
const root = path.resolve(__dirname, '..');
const harness = fs.readFileSync(path.join(__dirname, 'run_global_menu_sidebar_tests.cjs'), 'utf8');
const {compiler, stdlib} = new Function('fs', 'path', 'os', harness.slice(harness.indexOf('const cache ='), harness.indexOf('const source =')) + '; return {compiler, stdlib};')(fs, path, os);
const source = fs.readFileSync(path.join(root, 'app/src/main/java/com/aeonlab/toolkit/hooks/items/aeonlabextra/AeonLabExtraFeature.kt'), 'utf8');
const start = source.indexOf('    private fun sameRelativeLayoutParams(');
const end = source.indexOf('    private fun messageBindPosition(', start);
if (start < 0 || end < 0) throw Error('Production method boundaries missing');
let methods = source.slice(start, end);
if (process.argv.includes('--mutate')) methods = methods.replaceAll('expected.resolveLayoutDirection(layoutDirection)', '');
const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'details-params-'));
const fixture = path.join(dir, 'Params.kt');
fs.writeFileSync(fixture, `
open class ViewGroup {
 open class LayoutParams(var width: Int = -2, var height: Int = -2)
 open class MarginLayoutParams: LayoutParams() {
  var leftMargin = 0; var rightMargin = 0; var topMargin = 2; var bottomMargin = 0
  var marginStart = 12; var marginEnd = 0
  open fun resolveLayoutDirection(direction: Int) {
   leftMargin = if (direction == 0) marginStart else marginEnd
   rightMargin = if (direction == 0) marginEnd else marginStart
  }
 }
}
class RelativeLayout {
 class LayoutParams: ViewGroup.MarginLayoutParams() {
  val rules = IntArray(22)
  init { rules[20] = -1 }
  override fun resolveLayoutDirection(direction: Int) {
   super.resolveLayoutDirection(direction)
   // Model Android's conversion of ALIGN_PARENT_START into physical rules.
   rules[9] = if (direction == 0 && rules[20] != 0) -1 else 0
   rules[11] = if (direction == 1 && rules[20] != 0) -1 else 0
   rules[20] = 0
  }
 }
}
class LinearLayout {
 class LayoutParams: ViewGroup.MarginLayoutParams() {
  var gravity = 3; var weight = 0f
 }
}
${methods}
fun main() {
 for (direction in 0..1) {
  val current = RelativeLayout.LayoutParams().apply { resolveLayoutDirection(direction) }
  val expected = RelativeLayout.LayoutParams()
  check(sameRelativeLayoutParams(current, expected${methods.includes('layoutDirection: Int') ? ', direction' : ''})) { "Resolved relative params trigger redundant layout direction=" + direction }
  val changed = RelativeLayout.LayoutParams().apply { topMargin = 9 }
  check(!sameRelativeLayoutParams(current, changed${methods.includes('layoutDirection: Int') ? ', direction' : ''})) { "Real margin change lost" }
  val linear = LinearLayout.LayoutParams().apply { resolveLayoutDirection(direction) }
  check(sameLinearLayoutParams(linear, LinearLayout.LayoutParams()${methods.includes('layoutDirection: Int') ? ', direction' : ''})) { "Resolved linear params trigger redundant layout" }
  val changedLinear = LinearLayout.LayoutParams().apply { weight = 1f }
  check(!sameLinearLayoutParams(linear, changedLinear${methods.includes('layoutDirection: Int') ? ', direction' : ''}))
 }
 println("PASS: production parameter comparators: resolved LTR/RTL stable, real changes preserved")
}
`);
function run(args) {
 const r = spawnSync('java', args, {cwd:root, encoding:'utf8', timeout:60000});
 process.stdout.write(r.stdout || ''); process.stderr.write(r.stderr || '');
 if (r.error || r.status !== 0) throw r.error || Error('Parameter regression failed: ' + r.status);
}
const jar = path.join(dir, 'params.jar');
run(['-Xmx256m','-cp',compiler.join(path.delimiter),'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler','-no-stdlib','-no-reflect','-classpath',stdlib,'-d',jar,fixture]);
run(['-cp',[jar,stdlib].join(path.delimiter),'ParamsKt']);
