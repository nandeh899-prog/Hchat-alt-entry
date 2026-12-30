const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const {spawnSync} = require('node:child_process');
const root = path.resolve(__dirname, '..');
const dependencyHarness = fs.readFileSync(path.join(__dirname, 'run_global_menu_sidebar_tests.cjs'), 'utf8');
const {compiler, stdlib} = new Function('fs', 'path', 'os', dependencyHarness.slice(dependencyHarness.indexOf('const cache ='), dependencyHarness.indexOf('const source =')) + '; return {compiler, stdlib};')(fs, path, os);
const source = fs.readFileSync(path.join(root, 'app/src/main/java/com/aeonlab/toolkit/hooks/items/aeonlabextra/AeonLabExtraFeature.kt'), 'utf8');
function between(a, b) {
 const start = source.indexOf(a), end = source.indexOf(b, start);
 if (start < 0 || end < 0) throw Error('Missing production boundary: ' + a);
 return source.slice(start, end);
}
const state = between('    private data class AvatarDetailsSpacing(', '    private data class MessageDetailsConfig(');
let apply = between('    private fun applyAvatarDetailsSpacing(', '    private fun disableAvatarDetailsClipping(');
const expand = between('    private fun expandAvatarAboveSpacing(', '    private fun expandAvatarBelowSpacing(');
if (process.argv.includes('--mutate')) {
 const marker = 'val appliedTop = originalTop + aboveReserved';
 if (!apply.includes(marker)) throw Error('Mutation target missing');
 apply = apply.replace(marker, 'val appliedTop = originalTop + if (position == AeonLabExtraSettings.POSITION_AVATAR_ABOVE) reserved else 0');
}
const restore = between('    private fun restoreAvatarDetailsSpacing(', '    private fun isViewWithinRoot(');
const output = fs.mkdtempSync(path.join(os.tmpdir(), 'avatar-spacing-'));
const fixture = path.join(output, 'Spacing.kt');
fs.writeFileSync(fixture, `
import java.lang.ref.WeakReference
open class View
open class ViewGroup: View() { var clipChildren = true }
class RelativeLayout: ViewGroup() {
 var paddingTop = 5; var paddingBottom = 9; var paddingLeft = 0; var paddingRight = 0
 var clipToPadding = true; var writes = 0
 fun setPadding(l: Int, t: Int, r: Int, b: Int) {
  paddingLeft=l; paddingTop=t; paddingRight=r; paddingBottom=b; writes++
 }
}
object AeonLabExtraSettings {
 const val POSITION_AVATAR_ABOVE = "above"; const val POSITION_AVATAR_BELOW = "below"
}
class Harness {
 ${state}
 private val avatarDetailsSpacings = mutableMapOf<RelativeLayout, AvatarDetailsSpacing>()
 private fun restoreAvatarDetailsSpacingsAround(root: View, keep: RelativeLayout) {}
 private fun disableAvatarDetailsClipping(root: View, parent: RelativeLayout) =
  listOf(AvatarDetailsClipState(WeakReference(parent), parent.clipChildren))
 ${apply}
 ${expand}
 ${restore}
 fun clear(parent: RelativeLayout) { avatarDetailsSpacings.remove(parent)?.let { restoreAvatarDetailsSpacing(parent, it) } }
 fun apply(parent: RelativeLayout, position: String = "above", space: Int = 20) =
  applyAvatarDetailsSpacing(parent, parent, position, space)
 fun expand(parent: RelativeLayout, extra: Int) = expandAvatarAboveSpacing(parent, extra)
 fun clips(parent: RelativeLayout) = avatarDetailsSpacings[parent]!!.clipStates.size
}
fun main() {
 val h = Harness(); val p = RelativeLayout()
 h.apply(p)
 check(p.paddingTop == 25 && p.paddingBottom == 9)
 check(h.expand(p, 7) && p.paddingTop == 32)
 val settledWrites = p.writes
 repeat(8) {
  h.apply(p)
  check(p.paddingTop == 32) { "Same avatar-above bind resets expanded top spacing" }
 }
 check(p.writes == settledWrites) { "Stable repeated binds must not rewrite padding" }
 check(h.clips(p) == 1) { "Clipping restore state lost" }
 h.apply(p, space = 30)
 check(p.paddingTop == 35) { "Changed size/gap must recompute, not retain old extra" }
 h.apply(p, space = 10)
 check(p.paddingTop == 15) { "Smaller size/gap must release obsolete reserve" }
 h.apply(p, position = "below", space = 0)
 check(p.paddingTop == 5 && p.paddingBottom == 9) { "Below must restore native top" }
 h.apply(p)
 check(p.paddingTop == 25) { "Above after below must start fresh" }
 p.paddingTop = 60
 h.apply(p)
 check(p.paddingTop == 25) { "Externally changed geometry must invalidate expanded reserve" }
 check(!h.expand(p, 0))
 h.clear(p)
 check(p.paddingTop == 5 && p.paddingBottom == 9 && p.clipToPadding && p.clipChildren) { "Disable must restore original padding and clipping" }
 h.apply(p, position = "below", space = 12)
 check(p.paddingTop == 5 && p.paddingBottom == 21)
 h.clear(p)
 check(p.paddingTop == 5 && p.paddingBottom == 9)
 h.apply(p); h.expand(p, 7)
 p.paddingTop = 60; p.paddingBottom = 70
 h.clear(p)
 check(p.paddingTop == 60 && p.paddingBottom == 70) { "Cleanup must retain host-owned padding changes" }
 h.apply(p); h.expand(p, 7); h.clear(p)
 check(p.paddingTop == 60 && p.paddingBottom == 70) { "New lifecycle must capture fresh native geometry" }

 println("PASS: avatar-above expanded reserve stable across rebinds; size, position and external changes reset it")
}
`);
function run(args) {
 const r = spawnSync(process.env.JAVA || 'java', args, {cwd:root, encoding:'utf8', timeout:60000});
 process.stdout.write(r.stdout || ''); process.stderr.write(r.stderr || '');
 if (r.error || r.status !== 0) throw r.error || Error('Avatar spacing check failed: ' + r.status);
}
const jar = path.join(output, 'spacing.jar');
run(['-Xmx256m','-cp',compiler.join(path.delimiter),'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler','-no-stdlib','-no-reflect','-classpath',stdlib,'-d',jar,fixture]);
run(['-cp',[jar,stdlib].join(path.delimiter),'SpacingKt']);
