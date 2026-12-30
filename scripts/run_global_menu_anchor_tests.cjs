const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const {spawnSync} = require('node:child_process');
const root = path.resolve(__dirname, '..');
const harness = fs.readFileSync(path.join(__dirname, 'run_global_menu_sidebar_tests.cjs'), 'utf8');
eval(harness.slice(harness.indexOf('const cache ='), harness.indexOf('const source =')).replaceAll('const ', 'var '));
const source = fs.readFileSync(path.join(root, 'app/src/main/java/com/aeonlab/toolkit/hooks/items/conversationgroup/ConversationGlobalMenu.kt'), 'utf8');
const start = source.indexOf('    private fun findViewByDesc(');
const end = source.indexOf('    private fun idName(', start);
if (start < 0 || end < 0) throw Error('Method boundary missing');
let method = source.slice(start, end);
if (process.argv.includes('--mutate')) method = method.replace('if (!view.isShown) return null', '');
const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'global-anchor-'));
const fixture = path.join(dir, 'Anchor.kt');
fs.writeFileSync(fixture, `
open class View(var contentDescription: String? = null, var visible: Boolean = true) {
 var parent: View? = null
 val isShown: Boolean get() = visible && (parent?.isShown ?: true)
}
class ViewGroup: View() {
 val children = ArrayList<View>()
 val childCount get() = children.size
 fun getChildAt(index: Int) = children[index]
 fun add(view: View) { view.parent = this; children.add(view) }
}
${method}
fun main() {
 val root = ViewGroup()
 val hidden = View("更多功能按钮", false)
 val hiddenParent = ViewGroup().apply { visible = false }
 val nested = View("更多功能按钮")
 hiddenParent.add(nested)
 val actual = View("更多功能按钮")
 root.add(hidden); root.add(hiddenParent); root.add(actual)
 check(findViewByDesc(root, "更多功能按钮") === actual)
 actual.visible = false
 check(findViewByDesc(root, "更多功能按钮") == null)
 hiddenParent.visible = true
 check(findViewByDesc(root, "更多功能按钮") === nested)
 root.visible = false
 check(findViewByDesc(root, "更多功能按钮") == null)
 println("Global menu anchor: 4 production-method checks passed")
}
`);
function run(args) {
 const result = spawnSync('java', args, {cwd: root, encoding: 'utf8', timeout: 60000});
 process.stdout.write(result.stdout || '');
 process.stderr.write(result.stderr || '');
 if (result.error || result.status !== 0) throw result.error || Error('Anchor test failed: ' + result.status);
}
const artifact = path.join(dir, 'anchor.jar');
run(['-Xmx256m', '-cp', compiler.join(path.delimiter), 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler', '-no-stdlib', '-no-reflect', '-classpath', stdlib, '-d', artifact, fixture]);
run(['-cp', [artifact, stdlib].join(path.delimiter), 'AnchorKt']);
