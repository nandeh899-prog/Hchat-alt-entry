const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const {spawnSync} = require('node:child_process');
const root = path.resolve(__dirname, '..');
const harness = fs.readFileSync(path.join(__dirname, 'run_global_menu_sidebar_tests.cjs'), 'utf8');
const bootstrap = harness.slice(harness.indexOf('const cache ='), harness.indexOf('const source ='));
eval(bootstrap.replaceAll('const ', 'var '));
const source = fs.readFileSync(path.join(root, 'app/src/main/java/com/aeonlab/toolkit/hooks/items/theme/ThemeFeature.kt'), 'utf8');
function method(name) {
  const start = source.indexOf('    private fun ' + name + '(');
  if (start < 0) throw new Error('Missing method ' + name);
  const brace = source.indexOf('{', start);
  let depth = 1, end = brace + 1;
  while (depth && end < source.length) {
    const c = source[end++];
    if (c === '{') depth++;
    if (c === '}') depth--;
  }
  return source.slice(start, end);
}
// Structural checks complement the production ownership-method JVM checks below.
// They verify pruning occurs before any geometry/background access or recursion.
for (const name of ['walkBar', 'walkTop', 'walkBand']) {
  const start = source.indexOf('fun ' + name + '(v: View, d: Int) {');
  if (start < 0) throw new Error('Missing recursive walker ' + name);
  let prefix = source.slice(start, start + 420);
  if (process.argv.includes('--mutate-' + name)) {
    prefix = prefix.replace('if (insideIndependentSurface(v)) return', '');
  }
  if (!new RegExp('fun ' + name + '\\(v: View, d: Int\\) \\{\\s*if \\(d > \\d+\\) return\\s*if \\(insideIndependentSurface\\(v\\)\\) return\\s*val w =').test(prefix)) {
    throw new Error('Independent-surface pruning missing or too late: ' + name);
  }
}
console.log('Recursive surface pruning: 3 production-source structural checks passed');
let scan = method('settingsLikeVisible710');
let surface = method('insideIndependentSurface');
let repaint = method('repaintHomeHosts');
let panels = method('clearDesktopPanels1092');
if (process.argv.includes('--mutate-panels')) panels = panels.replace(
  'for (index in 0 until root.childCount)', 'for (index in 0 until minOf(1, root.childCount))');
if (!method('prepareVisiblePages1092').includes('clearDesktopPanels1092(decor)')) {
  throw new Error('Layout preparation does not use all-instance desktop cleanup');
}
let whites = method('collectWhiteTopViews').replaceAll('android.graphics.drawable.GradientDrawable', 'GradientDrawable');
if (process.argv.includes('--mutate-whites')) whites = whites.replace(
  'if (insideIndependentSurface(root)) return', '');
for (const [name, marker] of [
  ['headerHousekeeping', 'fun walk(v: View) {\n            if (insideIndependentSurface(v)) return'],
  ['clearDesktopWallpaper1092', 'fun walk(view: View) {\n            if (insideIndependentSurface(view)) return']
]) {
  if (!method(name).includes(marker)) throw new Error('Missing cleanup boundary: ' + name);
}
if (process.argv.includes('--mutate-repaint')) repaint = repaint.replace(
 'if (insideIndependentSurface(host)) return@forEach', 'if (false) return@forEach');
if (process.argv.includes('--mutate-hidden')) scan = scan.replace('!v.isShown ||', 'false ||');
if (process.argv.includes('--mutate-sidebar')) scan = scan.replace('v is com.aeonlab.toolkit.hooks.items.homesidebar.HomeSidebarPanel', 'false');
if (process.argv.includes('--mutate-owner')) surface = surface.replace('current is com.aeonlab.toolkit.hooks.items.homesidebar.HomeSidebarPanel', 'false');
// 1197: the periodic white-background cleaner must prune independent surfaces
// before reading/replacing backgrounds, and before pushing their children.
let neutralizer = method('neutralizeWhiteNinePatch');
if (process.argv.includes('--mutate-neutralizer')) neutralizer = neutralizer.replace(
  'if (insideIndependentSurface(v)) continue', '');
const popAt = neutralizer.indexOf('val v = stack.removeAt(');
const boundaryAt = neutralizer.indexOf('if (insideIndependentSurface(v)) continue', popAt);
const backgroundAt = neutralizer.indexOf('whiteClearedViews1088.contains(v)', popAt);
const recurseAt = neutralizer.indexOf('if (v is ViewGroup)', popAt);
if (popAt < 0 || boundaryAt < popAt || boundaryAt > backgroundAt || boundaryAt > recurseAt) {
  throw new Error('Periodic white-background cleaner lacks early independent-surface pruning');
}
console.log('Periodic white-background cleaner: early surface boundary passed');
const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'theme-surface-'));
const fixture = path.join(dir, 'Surface.kt');
fs.writeFileSync(fixture, `
package com.aeonlab.toolkit.hooks.items.homesidebar
open class View(var visibility: Int = VISIBLE, var top: Int = 0, var background: Any? = null) {
 companion object { const val VISIBLE = 0; const val GONE = 8 }
  var parent: View? = null
  var width = 1000
  val isShown: Boolean get() = visibility == VISIBLE && (parent?.isShown ?: true)
}
open class ViewGroup: View() {
 val children = ArrayList<View>()
 val childCount get() = children.size
 fun getChildAt(i: Int) = children[i]
 fun add(v: View) { v.parent = this; children.add(v) }
}
class HomeSidebarPanel: ViewGroup()
class AppBrandDesktopContainerView: ViewGroup()
val cleanedDesktops = ArrayList<View>()
fun clearDesktopWallpaper1092(view: View) { cleanedDesktops.add(view) }
val desktopOpenStates = java.util.WeakHashMap<View, Boolean>()
${method("desktopEntered")}
${method("desktopRetryAllowed")}
${panels}
val pageScrim = mutableMapOf<View, Boolean>()
${method('findPageAncestor')}
class TextView(val text: String): View()
class Glass
class ColorDrawable(val color: Int)
class ColorState(val defaultColor: Int)
class GradientDrawable(value: Int) { val color: ColorState? = ColorState(value) }
object Color {
 const val TRANSPARENT = 0
 fun alpha(c: Int) = c ushr 24
 fun red(c: Int) = (c ushr 16) and 255
 fun green(c: Int) = (c ushr 8) and 255
 fun blue(c: Int) = c and 255
}
${whites}
val settingsTitles710 = arrayOf("设置", "聊天")
val settingsOnlyTitles710 = arrayOf("关于微信", "朋友权限")
fun absTopOfView(v: View) = v.top
fun insideScrollable710(v: View) = false
fun isGlassBackground(bg: Any?) = bg is Glass
${scan}
${surface}
val homeImageDrawables = HashMap<View, Any>()
val homeImageHosts = HashMap<View, Any?>()
var lastHomeRepaintLogAt = 0L
val TAG = "test"
object SystemClock { fun uptimeMillis() = 10000L }
object HLog { fun i(message: String) {} }
fun idName(v: View) = "view"
${repaint}
fun main() {
 var checks = 0
 fun expect(value: Boolean) { checks++; check(value) { "boundary check $checks failed" } }
 val root = ViewGroup()
 expect(!settingsLikeVisible710(root))
 val hidden = ViewGroup().apply { visibility = View.GONE; add(TextView("设置")) }
 root.add(hidden)
 expect(!settingsLikeVisible710(root))
 val sidebar = HomeSidebarPanel().apply { add(TextView("设置")) }
 root.add(sidebar)
 expect(!settingsLikeVisible710(root))
 expect(insideIndependentSurface(sidebar.children[0]))
 val native = TextView("设置")
 root.add(native)
 expect(settingsLikeVisible710(root))
 native.visibility = View.GONE
 expect(!settingsLikeVisible710(root))
 val glass = ViewGroup().apply { background = Glass(); add(View()) }
 root.add(glass)
 expect(insideIndependentSurface(glass.children[0]))
 expect(!insideIndependentSurface(root))
 val nativeSettings = ViewGroup().apply {
  add(TextView("关于微信").apply { top = 500 })
  add(TextView("朋友权限").apply { top = 600 })
 }
 root.add(nativeSettings)
 expect(settingsLikeVisible710(root))
 val host = ViewGroup()
 val wallpaper = Any()
 homeImageHosts[host] = null
 homeImageDrawables[host] = wallpaper
 repaintHomeHosts(false)
 expect(host.background === wallpaper)
 val card = Glass()
 host.background = card
 repaintHomeHosts(false)
 expect(host.background === card)
 val inner = View()
 host.add(inner)
 homeImageHosts[inner] = null
 homeImageDrawables[inner] = wallpaper
 repaintHomeHosts(false)
 expect(inner.background == null)
 homeImageHosts[sidebar] = null
 homeImageDrawables[sidebar] = wallpaper
 repaintHomeHosts(false)
 expect(sidebar.background == null)
 host.background = null
 repaintHomeHosts(true)
 expect(host.background === wallpaper)
  val window = ViewGroup()
  val nativeWhite = View(background = ColorDrawable(0xFFF2F6FF.toInt()))
  val nativeGradient = View(background = GradientDrawable(0xFFFFFFFF.toInt()))
  val narrow = View(background = ColorDrawable(-1)).apply { width = 799 }
  val lower = View(background = ColorDrawable(-1)).apply { top = 301 }
  val transparent = View(background = ColorDrawable(0x00FFFFFF))
  val panel = HomeSidebarPanel()
  val sheet = ViewGroup().apply { background = GradientDrawable(0xFFF2F6FF.toInt()) }
  val nestedWhite = View(background = ColorDrawable(-1))
  sheet.add(nestedWhite)
  panel.add(sheet)
  val glassPanel = ViewGroup().apply {
   background = Glass()
   add(View(background = ColorDrawable(-1)))
  }
  listOf(nativeWhite, nativeGradient, narrow, lower, transparent, panel, glassPanel).forEach { window.add(it) }
  val found = ArrayList<View>()
  collectWhiteTopViews(window, found)
  expect(found.size == 2)
  expect(found.contains(nativeWhite) && found.contains(nativeGradient))
  expect(!found.contains(sheet) && !found.contains(nestedWhite))
  val direct = ArrayList<View>()
  collectWhiteTopViews(nestedWhite, direct)
  expect(direct.isEmpty())
  expect((sheet.background as GradientDrawable).color?.defaultColor == 0xFFF2F6FF.toInt())
  val desktopRoot = ViewGroup()
  val offscreenDesktop = AppBrandDesktopContainerView().apply { top = -2000 }
  val visibleDesktop = AppBrandDesktopContainerView()
  desktopRoot.add(offscreenDesktop)
  desktopRoot.add(ViewGroup().apply { add(visibleDesktop) })
  desktopRoot.add(HomeSidebarPanel().apply { add(AppBrandDesktopContainerView()) })
  desktopRoot.add(ViewGroup().apply { background = Glass(); add(AppBrandDesktopContainerView()) })
  desktopRoot.add(View())
  clearDesktopPanels1092(desktopRoot)
  expect(cleanedDesktops.size == 2)
  expect(cleanedDesktops[0] === offscreenDesktop && cleanedDesktops[1] === visibleDesktop)
  cleanedDesktops.clear()
  clearDesktopPanels1092(visibleDesktop)
  expect(cleanedDesktops.single() === visibleDesktop)
  expect(desktopOpenStates.size == 2)
  expect((0..5).count { desktopRetryAllowed(it,true,true) } == 3)
  expect(!desktopRetryAllowed(0,false,true))
  expect(!desktopRetryAllowed(0,true,false))
  expect(!desktopRetryAllowed(3,true,true))
  expect(!desktopEntered(offscreenDesktop, 288, 2700))
  expect(desktopEntered(visibleDesktop, 1620, 2700))
  clearDesktopPanels1092(visibleDesktop)
  expect(!desktopEntered(visibleDesktop, 2700, 2700))
  expect(!desktopEntered(visibleDesktop, 1400, 2700))
  expect(!desktopEntered(visibleDesktop, 1800, 2700))
  expect(!desktopEntered(visibleDesktop, 0, 2700))
  expect(desktopEntered(visibleDesktop, 2700, 2700))
  expect(desktopEntered(offscreenDesktop, 2700, 2700))
  val homePage = ViewGroup()
  pageScrim[homePage] = true
  val reusedList = View()
  homePage.add(reusedList)
  expect(findPageAncestor(reusedList) === homePage)
  homePage.children.remove(reusedList)
  homePage.add(visibleDesktop)
  visibleDesktop.add(reusedList)
  expect(findPageAncestor(reusedList) == null)
  pageScrim[reusedList] = true
  expect(findPageAncestor(reusedList) == null)
  pageScrim.remove(reusedList)
  visibleDesktop.children.remove(reusedList)
  homePage.add(reusedList)
  expect(findPageAncestor(reusedList) === homePage)
  val side = HomeSidebarPanel()
  homePage.add(side)
  val sideList = View()
  side.add(sideList)
  expect(findPageAncestor(sideList) == null)
  println("Theme surface boundary: $checks production-method checks passed")
}
`);
function run(args) {
 const r = spawnSync('java', args, {cwd: root, encoding: 'utf8', timeout: 60000});
 process.stdout.write(r.stdout || '');
 process.stderr.write(r.stderr || '');
 if (r.error || r.status !== 0) throw r.error || new Error('JVM check failed: ' + r.status);
}
const artifact = path.join(dir, 'surface.jar');
run(['-Xmx256m', '-cp', compiler.join(path.delimiter), 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler', '-no-stdlib', '-no-reflect', '-classpath', stdlib, '-d', artifact, fixture]);
run(['-cp', [artifact, stdlib].join(path.delimiter), 'com.aeonlab.toolkit.hooks.items.homesidebar.SurfaceKt']);
