const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const {spawnSync} = require('node:child_process');
const root = path.resolve(__dirname, '..');
const harness = fs.readFileSync(path.join(__dirname, 'run_global_menu_sidebar_tests.cjs'), 'utf8');
eval(harness.slice(harness.indexOf('const cache ='), harness.indexOf('const source =')).replaceAll('const ', 'var '));
const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'chat-title-anchor-'));
const source = fs.readFileSync(path.join(root, 'app/src/main/java/com/aeonlab/toolkit/hooks/items/conversationgroup/GlobalMenuChatTitleAnchor.kt'), 'utf8');
let candidate = source;
if (process.argv.includes('--mutate')) candidate = candidate.replace('returns.size != 1', 'returns.isEmpty()').replace('returns.single()', 'returns.first()');
if (process.argv.includes('--mutate-budget')) {
 candidate = candidate.replace('if (budget < 0) break', '').replace('if (titleBudget < 0) break', '');
}
if (process.argv.includes('--mutate-title-budget')) {
 const stop = 'if (titleBudget < 0) break';
 if (!candidate.includes(stop)) throw Error('Title budget mutation target missing');
 candidate = candidate.replace(stop, '');
}
fs.writeFileSync(path.join(dir, 'Candidate.kt'), candidate);
fs.writeFileSync(path.join(dir, 'Views.kt'), `
package android.view
class Metrics { val density = 3f }
class Resources {
 val displayMetrics = Metrics()
 fun getResourceEntryName(id: Int): String = if (id == 1) "actionbar_up_indicator" else "other"
}
open class View {
 companion object { const val NO_ID = -1 }
 var id = NO_ID
 val resources = Resources()
 var parent: ViewGroup? = null
 var width = 0
 var height = 0
 var x = 0
 var y = 0
 var visible = true
 var alpha = 1f
 var onScreen = true
 fun getGlobalVisibleRect(r: android.graphics.Rect): Boolean {
  r.left=x; r.right=x+width; r.top=y; r.bottom=y+height
  return onScreen && isShown && isAttachedToWindow
 }
 var attached = true
 var isClickable = false
 val isShown: Boolean get() = visible && (parent?.isShown ?: true)
 val isAttachedToWindow: Boolean get() = attached && (parent?.isAttachedToWindow ?: true)
 fun getLocationOnScreen(out: IntArray) { out[0] = x; out[1] = y }
}
open class ViewGroup: View() {
 companion object { var childReads=0 }
 val children = ArrayList<View>()
 val childCount get() = children.size
 fun getChildAt(index: Int): View { childReads++; return children[index] }
 fun add(view: View) { children.add(view); view.parent = this }
}
`);
fs.writeFileSync(path.join(dir, 'Widgets.kt'), `
package android.widget
open class ImageView: android.view.View()
open class TextView: android.view.View() { var text: CharSequence? = null }
`);
fs.writeFileSync(path.join(dir, 'Checks.kt'), `
package com.aeonlab.toolkit.hooks.items.conversationgroup
import android.view.*
import android.widget.*
class ChattingUILayout: ViewGroup()
class Tree {
 val host = ViewGroup().apply { width = 1240; height = 2772 }
 val bar = ViewGroup().apply { width = 1216; height = 149; x = 12; y = 151 }
 val back = ViewGroup().apply { id = 1; width = 251; height = 149; x = 12; y = 151 }
 val menu = ViewGroup().apply { width = 174; height = 149; x = 1054; y = 151 }
 val icon = ImageView().apply { width = 174; height = 149; x = 1054; y = 151; isClickable = true }
 val title = TextView().apply { width = 500; height = 100; x = 300; y = 170; text = "title" }
 init { host.add(bar); bar.add(back); bar.add(title); bar.add(menu); menu.add(icon) }
 fun resolve() = GlobalMenuChatTitleAnchor.resolve(host)
}
fun main() {
 var checks = 0
 fun verify(block: (Tree) -> Unit) { block(Tree()); checks++ }
 verify { check(it.resolve() === it.icon) } // no description or obfuscated ID needed
 verify { it.back.visible = false; check(it.resolve() == null) }
 verify { it.bar.visible = false; check(it.resolve() == null) }
 verify { it.icon.attached = false; check(it.resolve() == null) }
 verify { it.icon.isClickable = false; check(it.resolve() == null) }
 verify { it.bar.height = 2000; check(it.resolve() == null) }
 verify { it.bar.y = 1000; check(it.resolve() == null) }
 verify { it.bar.width = 300; check(it.resolve() == null) }
 verify { it.title.width = 800; check(it.resolve() == null) }
 verify { it.host.add(View().apply { id = 1 }); check(it.resolve() == null) { "AMBIGUOUS_RETURN_MUST_REJECT" } }
 verify { it.menu.add(ImageView().apply { width = 50; height = 50; x = 1100; y = 160; isClickable = true }); check(it.resolve() == null) }
 verify { it.host.add(ImageView().apply { width = 50; height = 50; x = 1100; y = 160; isClickable = true }); check(it.resolve() === it.icon) }
 verify { it.host.attached = false; check(it.resolve() == null) }
 verify { repeat(2050) { _ -> it.host.add(View()) }; check(it.resolve() == null) }
 verify { repeat(130) { _ -> it.bar.add(View()) }; check(it.resolve() == null) }
 verify { it.menu.x = 100; it.icon.x = 100; check(it.resolve() == null) }
 verify {
  repeat(10000) { _ -> it.host.add(View()) }
  ViewGroup.childReads=0
  check(it.resolve() == null)
  check(ViewGroup.childReads <= 2048) { "WIDE_TREE_CHILD_READ_BUDGET: "+ViewGroup.childReads }
 }
 verify {
  repeat(1500) { _ -> it.bar.add(View()) }
  ViewGroup.childReads=0
  check(it.resolve() == null)
  check(ViewGroup.childReads <= 1700) { "TITLE_CHILD_READ_BUDGET: "+ViewGroup.childReads }
 }
 verify { tree ->
  val api = GlobalMenuChatTitleAnchor
  val chat = ChattingUILayout().apply { width=1240; height=2400; y=300 }
  tree.host.add(chat)
  chat.onScreen=false
  check(api.scene(tree.host, 0L) == null)
  chat.onScreen=true
  check(api.scene(tree.host, 100L)?.anchor === tree.icon)
  ViewGroup.childReads=0
  check(api.scene(tree.host, 101L)?.anchor === tree.icon)
  chat.y=1200
  val moved=api.scene(tree.host, 102L)
  check(moved != null && moved.anchor == null) { "STALE_CHAT_TITLE" }
  chat.y=300
  check(api.scene(tree.host, 102L)?.anchor === tree.icon)
  check(ViewGroup.childReads==0)
  tree.icon.visible=false
  val pending=api.scene(tree.host, 102L)
  check(pending != null && pending.anchor == null)
  tree.icon.visible=true
  api.invalidate()
  check(api.scene(tree.host, 103L)?.anchor === tree.icon)
  check(api.scene(Tree().host, 104L) == null)
  chat.alpha=0f
  check(api.scene(tree.host, 105L) == null)
  chat.alpha=1f
  chat.y=1200
  api.invalidate()
  val detachedBar=api.scene(tree.host, 106L)
  check(detachedBar != null && detachedBar.anchor == null)
 }
 verify { tree ->
  val api=GlobalMenuChatTitleAnchor
  api.rememberHome(tree.host,850,188,74)
  check(tree.resolve() === tree.icon)
  check(api.preferredPosition(tree.icon,74)==(850 to 188))
  tree.title.width=620
  check(tree.resolve() === tree.icon)
  check(api.preferredPosition(tree.icon,74) == null)
  tree.title.width=500;tree.host.width=1260
  check(tree.resolve() === tree.icon)
  check(api.preferredPosition(tree.icon,74) == null)
 }
 verify { tree ->
  val api=GlobalMenuChatTitleAnchor
  val chat=ChattingUILayout().apply {width=1240;height=2400;y=151}
  tree.host.children.remove(tree.bar)
  chat.add(tree.bar);tree.host.add(chat)
  val other=View().apply {id=1;width=90;height=100;x=12;y=151}
  tree.host.add(other)
  check(tree.resolve() == null)
  check(api.resolve(tree.host,chat) === tree.icon) { "GROUP_ACTIVE_RETURN" }
  chat.add(View().apply {id=1;width=90;height=100;x=12;y=151})
  check(api.resolve(tree.host,chat) == null) { "GROUP_AMBIGUOUS_RETURN" }
 }
 verify { tree ->
  val chat=ChattingUILayout().apply {width=1240;height=2400;y=300}
  tree.host.add(chat)
  tree.host.add(View().apply {id=1;width=90;height=100;x=12;y=151})
  check(GlobalMenuChatTitleAnchor.resolve(tree.host,chat) == null)
 }
 println("Chat title anchor: " + checks + " production-helper model checks passed")
}
`);
fs.writeFileSync(path.join(dir, 'Rect.kt'), 'package android.graphics\nclass Rect { var left=0; var right=0; var top=0; var bottom=0 }');
const inputs = ['Rect.kt', 'Candidate.kt', 'Views.kt', 'Widgets.kt', 'Checks.kt'].map(f => path.join(dir, f));
const jarOut = path.join(dir, 'check.jar');
function run(args) {
 const r = spawnSync('java', args, {cwd: root, encoding: 'utf8', timeout: 60000});
 process.stdout.write(r.stdout || '');
 process.stderr.write(r.stderr || '');
 if (r.error || r.status !== 0) throw r.error || Error('Chat title model failed: ' + r.status);
}
run(['-Xmx256m', '-cp', compiler.join(path.delimiter), 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler', '-no-stdlib', '-no-reflect', '-classpath', stdlib, '-d', jarOut, ...inputs]);
run(['-cp', [jarOut, stdlib].join(path.delimiter), 'com.aeonlab.toolkit.hooks.items.conversationgroup.ChecksKt']);
