const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const {spawnSync} = require('node:child_process');
const root = path.resolve(__dirname, '..');
const harness = fs.readFileSync(path.join(__dirname, 'run_global_menu_sidebar_tests.cjs'), 'utf8');
const bootstrap = harness.slice(harness.indexOf('const cache ='), harness.indexOf('const source ='));
eval(bootstrap.replaceAll('const ', 'var '));
const source = fs.readFileSync(path.join(root, 'app/src/main/java/com/aeonlab/toolkit/hooks/items/homelistcard/HomeListCardFeature.kt'), 'utf8');
const start = source.indexOf('    private fun styleSingleRow(');
if (start < 0) throw new Error('Missing production row method');
let end = source.indexOf('{', start) + 1, depth = 1;
while (depth && end < source.length) {
  const c = source[end++];
  if (c === '{') depth++;
  if (c === '}') depth--;
}
let method = source.slice(start, end);
if (process.argv.includes('--mutate-padding')) {
  method = method.replace('val desiredL = saved.paddingLeft + sidePx', 'val desiredL = row.paddingLeft + sidePx');
}
if (process.argv.includes('--mutate-reuse')) {
  method = method.replace('val reusedCard = saved.cardDrawable', 'val reusedCard: LiquidGlassCardDrawable? = null');
}
const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'home-row-stability-'));
const fixture = path.join(dir, 'Rows.kt');
fs.writeFileSync(fixture, `
import java.lang.ref.WeakReference
import kotlin.math.roundToInt
open class View {
 var background: Any? = Any()
 var elevation = 2f
 var paddingLeft = 2; var paddingTop = 3; var paddingRight = 4; var paddingBottom = 5
 var paddingWrites = 0
 fun setPadding(l: Int, t: Int, r: Int, b: Int) {
  paddingWrites++; paddingLeft=l; paddingTop=t; paddingRight=r; paddingBottom=b
 }
}
data class LiquidGlassCardStyle(
 val glassEnabled: Boolean, val cornerRadiusDp: Float, val blurRadiusDp: Float,
 val bgAlpha: Float, val refractionDp: Float, val dispersion: Float, val isDark: Boolean,
 val insetLeftDp: Float, val insetTopDp: Int, val insetRightDp: Float, val insetBottomDp: Int)
class LiquidGlassCardDrawable(
 val hostViewRef: WeakReference<View>, val initialBackdropSourceRef: WeakReference<View>?,
 initialStyle: LiquidGlassCardStyle, val density: Float) {
 var style = initialStyle
 fun updateStyle(value: LiquidGlassCardStyle) { style = value }
}
data class RowSavedState(
 val background: Any?, val paddingLeft: Int, val paddingTop: Int,
 val paddingRight: Int, val paddingBottom: Int, val originalElevation: Float,
 var signature: Int, var cardDrawable: LiquidGlassCardDrawable? = null,
 var desiredPaddingLeft: Int = 0, var desiredPaddingTop: Int = 0,
 var desiredPaddingRight: Int = 0, var desiredPaddingBottom: Int = 0,
 var desiredPaddingSet: Boolean = false)
class Config {
 val glassEnabled = true; val cornerRadius = 16f; val blurRadius = 12f
 val bgAlpha = 0.5f; val refraction = 1f; val dispersion = 0.1f
 var sideMargin = 4f; var verticalGap = 5; val textColor = ""
}
object HomeListCardSettings { fun parseColorOrNull(s: String): Int? = null }
class Production {
 val styledRows = HashMap<View, RowSavedState>()
 val config = Config()
 var styleSignature = 1
 val cachedCustomTextColor: Int? = null
 fun applyRowTextColor(row: View, color: Int) {}
 fun cleanRowDescendants(row: View, density: Float) {}
${method}
 fun test() {
  var checks = 0
  fun expect(ok: Boolean) { checks++; check(ok) { "row stability check " + checks + " failed" } }
  val row = View()
  val source = View()
  styleSingleRow(row, source, false, 2f, false)
  val card = row.background
  expect(card is LiquidGlassCardDrawable)
  expect(row.paddingLeft == 10 && row.paddingRight == 12)
  expect(row.paddingTop == 9 && row.paddingBottom == 9)
  expect(row.elevation == 0f)
  val writes = row.paddingWrites
  repeat(20) { styleSingleRow(row, source, false, 2f, false) }
  expect(row.background === card)
  expect(row.paddingWrites == writes)
  row.background = Any()
  row.setPadding(2, 3, 4, 5)
  styleSingleRow(row, source, false, 2f, false)
  expect(row.background === card)
  expect(row.paddingLeft == 10 && row.paddingTop == 9)
  styleSingleRow(row, source, false, 2f, true)
  expect(row.background === card)
  expect(row.paddingLeft == 10 && row.paddingRight == 12)
  expect(row.paddingTop == 9 && row.paddingBottom == 9)
  config.sideMargin = 6f
  config.verticalGap = 6
  styleSignature++
  styleSingleRow(row, source, true, 2f, false)
  expect(row.background === card)
  expect(row.paddingLeft == 14 && row.paddingRight == 16)
  expect(row.paddingTop == 9 && row.paddingBottom == 11)
  val saved = styledRows.getValue(row)
  expect(saved.desiredPaddingSet && saved.desiredPaddingLeft == 14)
  expect(saved.signature == styleSignature)
  println("Home row stability: " + checks + " production-method checks passed")
 }
}
fun main() = Production().test()
`);
const jarFile = path.join(dir, 'rows.jar');
function run(args) {
  const r = spawnSync('java', args, {cwd: root, encoding: 'utf8', timeout: 60000});
  process.stdout.write(r.stdout || '');
  process.stderr.write(r.stderr || '');
  if (r.error || r.status !== 0) throw r.error || new Error('Production row test failed: ' + r.status);
}
run(['-Xmx256m', '-cp', compiler.join(path.delimiter), 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler',
 '-no-stdlib', '-no-reflect', '-classpath', stdlib, '-d', jarFile, fixture]);
run(['-cp', [jarFile, stdlib].join(path.delimiter), 'RowsKt']);
