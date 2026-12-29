const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const {spawnSync} = require('node:child_process');
const root = path.resolve(__dirname, '..');
const cache = path.join(os.homedir(), '.gradle/caches/modules-2/files-2.1');
function jar(group, name, version) {
  const dir = path.join(cache, group, name, version);
  for (const hash of fs.readdirSync(dir)) {
    const file = path.join(dir, hash, `${name}-${version}.jar`);
    if (fs.existsSync(file)) return file;
  }
  throw new Error(`Missing dependency: ${dir}`);
}
const stdlib = jar('org.jetbrains.kotlin', 'kotlin-stdlib', '2.4.0');
const compiler = [
  jar('org.jetbrains.kotlin', 'kotlin-compiler-embeddable', '2.4.0'), stdlib,
  jar('org.jetbrains.kotlin', 'kotlin-reflect', '2.3.20'),
  jar('org.jetbrains.kotlinx', 'kotlinx-coroutines-core-jvm', '1.8.0'),
  jar('org.jetbrains', 'annotations', '13.0')
];
const source = fs.readFileSync(path.join(root,
  'app/src/main/java/com/aeonlab/toolkit/hooks/items/conversationgroup/ConversationGlobalMenu.kt'), 'utf8');
for (const activity of ['current', 'activity']) {
  if (!source.includes(`MiuixSettingsPage.isShowing(${activity}) || hasVisibleSidebar(host)`))
    throw new Error(`Missing sidebar gate: ${activity}`);
}
const start = source.indexOf('    private fun hasVisibleSidebar(');
const end = source.indexOf('    private fun positionOverlayEntry(', start);
if (start < 0 || end < 0) throw new Error('Production method boundary missing');
let method = source.slice(start, end);
if (process.argv.includes('--mutate')) method = method.replace('child.visibility == View.VISIBLE', 'child.isOpen');
const output = fs.mkdtempSync(path.join(os.tmpdir(), 'global-menu-sidebar-'));
const fixture = path.join(output, 'SidebarGate.kt');
fs.writeFileSync(fixture, `
package com.aeonlab.toolkit.hooks.items.homesidebar
open class View(var visibility: Int = VISIBLE) {
    companion object { const val VISIBLE = 0; const val INVISIBLE = 4; const val GONE = 8 }
}
class ViewGroup(val children: MutableList<View> = mutableListOf()): View() {
    val childCount get() = children.size
    fun getChildAt(index: Int) = children[index]
}
class HomeSidebarPanel(visibility: Int = View.GONE, var isOpen: Boolean = false): View(visibility)
${method}
fun main() {
    val host = ViewGroup()
    var checks = 0
    fun expect(expected: Boolean) {
        checks++
        check(hasVisibleSidebar(host) == expected) { "Sidebar check $checks failed" }
    }
    expect(false)
    host.children.add(View()); expect(false)
    val sidebar = HomeSidebarPanel()
    host.children.add(sidebar); expect(false)
    sidebar.visibility = View.VISIBLE; sidebar.isOpen = true; expect(true)
    sidebar.isOpen = false; expect(true) // closing animation is still visible
    sidebar.visibility = View.GONE; expect(false)
    sidebar.visibility = View.INVISIBLE; expect(false)
    host.children.add(HomeSidebarPanel(View.VISIBLE, false)); expect(true)
    host.children.clear(); expect(false)
    println("Global menu sidebar: $checks production-method checks passed")
}
`);
function run(args) {
  const result = spawnSync(process.env.JAVA || 'java', args,
    {cwd: root, encoding: 'utf8', timeout: 60000});
  process.stdout.write(result.stdout || '');
  process.stderr.write(result.stderr || '');
  if (result.error || result.status !== 0) throw result.error || new Error(`JVM check failed: ${result.status}`);
}
const artifact = path.join(output, 'sidebar.jar');
run(['-Xmx256m', '-cp', compiler.join(path.delimiter), 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler',
  '-no-stdlib', '-no-reflect', '-classpath', stdlib, '-d', artifact, fixture]);
run(['-cp', [artifact, stdlib].join(path.delimiter),
  'com.aeonlab.toolkit.hooks.items.homesidebar.SidebarGateKt']);
