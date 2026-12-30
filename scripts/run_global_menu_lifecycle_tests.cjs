const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const {spawnSync} = require('node:child_process');
const root = path.resolve(__dirname, '..');
const harness = fs.readFileSync(path.join(__dirname, 'run_global_menu_sidebar_tests.cjs'), 'utf8');
eval(harness.slice(harness.indexOf('const cache ='), harness.indexOf('const source =')).replaceAll('const ', 'var '));
const source = fs.readFileSync(path.join(root, 'app/src/main/java/com/aeonlab/toolkit/hooks/items/conversationgroup/ConversationGlobalMenu.kt'), 'utf8');
const start = source.indexOf('    private fun mountOverlayEntry(');
const end = source.indexOf('    /**', start);
if (start < 0 || end < 0) throw Error('Production method boundary missing');
let method = source.slice(start, end);
if (process.argv.includes('--mutate')) method = method.replace('?.takeIf { it.context === activity }', '');
const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'global-lifecycle-'));
const fixture = path.join(dir, 'Lifecycle.kt');
fs.writeFileSync(fixture, `
class Activity { val window = Window() }
class Window { var decorView: View? = ViewGroup() }
open class View(val context: Activity? = null) {
 var parent: ViewGroup? = null
 var tag: String? = null
 fun bringToFront() {}
}
class TextView(context: Activity): View(context)
class ViewGroup: View() {
 val children = ArrayList<View>()
 class LayoutParams(val width: Int, val height: Int) {
  companion object { const val WRAP_CONTENT = -2; const val MATCH_PARENT = -1 }
 }
 fun addView(view: View, params: LayoutParams) { check(view.parent == null); children.add(view); view.parent = this }
 fun removeView(view: View) { children.remove(view); view.parent = null }
}
object Process { fun myPid() = 1 }
object HLog { fun e(message: String, error: Throwable) { throw error } }
object Subject {
 private const val TAG = "test"
 private const val ENTRY_TAG = "aeonlab_global_menu_entry"
 var overlayEntry: java.lang.ref.WeakReference<TextView>? = null
 var ownEntryRef: java.lang.ref.WeakReference<View>? = null
 var created = 0
 var positioned = 0
 fun buildEntryView(activity: Activity) = TextView(activity).also { it.tag = ENTRY_TAG; created++ }
 fun findViewByTag(host: ViewGroup, tag: String) = host.children.firstOrNull { it.tag == tag }
 fun trace(message: String) {}
 fun positionOverlayEntry(activity: Activity, host: ViewGroup, entry: View) { positioned++; check(entry.context === activity) { "Entry retains obsolete Activity/context/click owner" } }
 ${method}
 fun mount(activity: Activity) = mountOverlayEntry(activity)
}
fun main() {
 val first = Activity()
 check(Subject.mount(first))
 val entry = Subject.overlayEntry!!.get()!!
 check(Subject.mount(first))
 check(Subject.overlayEntry!!.get() === entry && Subject.created == 1)
 val second = Activity()
 check(Subject.mount(second))
 val replacement = Subject.overlayEntry!!.get()!!
 check(replacement !== entry && replacement.context === second)
 check(entry.parent === first.window.decorView)
 check(Subject.ownEntryRef!!.get() === replacement)
 check(Subject.mount(second) && Subject.created == 2 && Subject.positioned == 4)
 val missingWindow = Activity().apply { window.decorView = null }
 check(!Subject.mount(missingWindow) && Subject.created == 2)
 println("Global menu lifecycle: same-owner reuse, new-owner replacement, old-tree isolation, positioning and missing-root checks passed")
}
`);
function run(args) {
 const result = spawnSync('java', args, {cwd: root, encoding: 'utf8', timeout: 60000});
 process.stdout.write(result.stdout || '');
 process.stderr.write(result.stderr || '');
 if (result.error || result.status !== 0) throw result.error || Error('Lifecycle check failed: ' + result.status);
}
const artifact = path.join(dir, 'lifecycle.jar');
run(['-Xmx256m', '-cp', compiler.join(path.delimiter), 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler', '-no-stdlib', '-no-reflect', '-classpath', stdlib, '-d', artifact, fixture]);
run(['-cp', [artifact, stdlib].join(path.delimiter), 'LifecycleKt']);
