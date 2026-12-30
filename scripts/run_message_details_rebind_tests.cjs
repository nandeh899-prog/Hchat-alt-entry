const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const {spawnSync} = require('node:child_process');
const root = path.resolve(__dirname, '..');
const harness = fs.readFileSync(path.join(__dirname, 'run_global_menu_sidebar_tests.cjs'), 'utf8');
const {compiler, stdlib} = new Function('fs', 'path', 'os', harness.slice(harness.indexOf('const cache ='), harness.indexOf('const source =')) + '; return {compiler, stdlib};')(fs, path, os);
const source = fs.readFileSync(path.join(root, 'app/src/main/java/com/aeonlab/toolkit/hooks/items/aeonlabextra/AeonLabExtraFeature.kt'), 'utf8');

const start = source.indexOf('    private fun captureMessageDetailsBindState(');
const end = source.indexOf('    private fun hookOnce(', start);
if (start < 0 || end < 0) throw Error('Production capture boundary missing');
let method = source.slice(start, end);
if (process.argv.includes('--mutate')) method = method.replace('if (!canRetainMessageDetailsLabel(root, holder, message))', 'if (true)');
if (process.argv.includes('--mutate-avatar-cancel')) {
 const target = 'messageDetailsAvatarLayoutCallbacks.cancel(root)';
 if (!method.includes(target)) throw Error('Avatar cancellation mutation boundary missing');
 method = method.replace(target, 'Unit');
}
// Avatar cancellation is verified independently below.
if (!source.includes('nativeMessage?.let(::messageId) ?: 0L')) throw Error('Missing bind-time identity snapshot');
const afterStart = source.indexOf('                        val stack = messageDetailsBindStates.get()', source.indexOf('override fun afterHookedMethod(param: MethodHookParam)', source.indexOf('fun installMessageDetails()')));
const afterEnd = source.indexOf('\n                    }\n                })', afterStart);
if (afterStart < 0 || afterEnd < 0) throw Error('Production after-hook boundary missing');
const afterMethod = source.slice(afterStart, afterEnd);
if (process.argv.includes('--mutate-after')) {
 if (!afterMethod.includes('state.root?.let(::clearExcludedMessageDetails)')) throw Error('Cleanup mutation target missing');
}
const testedAfter = process.argv.includes('--mutate-after')
 ? afterMethod.replace('state.root?.let(::clearExcludedMessageDetails)', 'Unit') : afterMethod;
const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'details-rebind-'));
const fixture = path.join(dir, 'Rebind.kt');
fs.writeFileSync(fixture, `
open class View { var tag: Any? = null; var parent: View? = null }
class Holder(val root: View)
class Message(var id: Long)
data class MessageDetailsBindState(val holder: Any?, val root: View? = null, var message: Any? = null)
data class Binding(val root: View, val holder: Any, val messageIdSnapshot: Long)
class Queue { var cancelled = 0; fun cancel(root: View) { cancelled++ } }
class Config(var enabled: Boolean = true)
class MethodHookParam(val thisObject: Any? = null, val args: Array<Any?>? = null, val failed: Boolean = false) {
 fun hasThrowable() = failed
}
class Harness {
 val messageDetailsConfig = Config()
 val messageDetailsBindStates = ThreadLocal<java.util.ArrayDeque<MessageDetailsBindState>>()
 val messageDetailsAttachCallbacks = Queue()
  val messageDetailsLayoutCallbacks = Queue()
  val messageDetailsAvatarLayoutCallbacks = Queue()
  val messageDetailsRetryListeners = Queue()
 val messageDetailsBindTokens = mutableMapOf<View, Any>()
 val messageDetailsBindings = mutableMapOf<View, Binding>()
 val TAG_MESSAGE_DETAILS_VIEW = "label"
 var removes = 0
 var clears = 0
 var inserts = 0
 var insertedMessage: Any? = null
 fun clearExcludedMessageDetails(root: View) { clears++ }
 fun bindBottomMessageDetails(bindObject: Any?, args: Array<Any?>?, attempt: Int, holder: Any?, message: Any?) {
  inserts++; insertedMessage = message
 }
 fun logger(text: String, failure: Throwable) { throw failure }
 fun after(param: MethodHookParam) {
 ${testedAfter}
 }

 fun messageBindHolder(args: Array<Any?>?) = args?.getOrNull(0) as? Holder
 fun findRootView(holder: Holder): View? = holder.root
 fun isScrollingContainer(root: View) = false
 fun messageRowRoot(root: View) = root
 fun isMessageDetailsHolder(holder: Any, root: View) = true
 fun resolveMessageFromBindArgs(args: Array<Any?>?) = args?.getOrNull(1) as? Message
 fun messageId(message: Any) = (message as Message).id
 fun messageBindPosition(args: Array<Any?>?) = args?.getOrNull(1) as? Int
 fun resolveMessageFromAdapter(adapter: Any?, position: Int?): Any? = if (position != null) adapter else null
 fun isViewWithinRoot(label: View, root: View) = label.parent === root
 fun removeTaggedMessageDetailsViews(root: View) { removes++ }
 ${method}
 fun captureAdapter(holder: Holder, message: Message?) = captureMessageDetailsBindState(message, arrayOf(holder, 0))
 fun capture(holder: Holder, message: Message?) = captureMessageDetailsBindState(null, arrayOf(holder, message))
}
fun main() {
 val root = View(); val holder = Holder(root); root.tag = holder
 val nested = Harness()
 nested.messageDetailsBindStates.set(java.util.ArrayDeque<MessageDetailsBindState>().apply { add(MessageDetailsBindState(holder, root)) })
 nested.capture(holder, Message(7))
 check(nested.removes == 0 && nested.messageDetailsRetryListeners.cancelled == 0) { "Nested bind must defer cleanup" }
 check(nested.messageDetailsAvatarLayoutCallbacks.cancelled == 0) { "AVATAR_NESTED_BIND_CANCELLED" }

 var checks = 0
 fun scenario(id: Long?, saved: Long = 7, sameHolder: Boolean = true,
              attached: Boolean = true, enabled: Boolean = true,
              validTag: Boolean = true, sameRoot: Boolean = true,
              adapter: Boolean = false, expectedRemoves: Int) {
  val h = Harness(); h.messageDetailsConfig.enabled = enabled
  val label = View().apply {
   tag = if (validTag) h.TAG_MESSAGE_DETAILS_VIEW else "foreign"
   parent = if (attached) root else View()
  }
  h.messageDetailsBindings[label] = Binding(if (sameRoot) root else View(), if (sameHolder) holder else Holder(root), saved)
  val oldToken = Any(); h.messageDetailsBindTokens[root] = oldToken
  val message = id?.let(::Message)
  if (adapter) h.captureAdapter(holder, message) else h.capture(holder, message)
  check(h.removes == expectedRemoves) { "Rebind scenario " + checks + " removal mismatch" }
  check(h.messageDetailsAttachCallbacks.cancelled == 1 && h.messageDetailsLayoutCallbacks.cancelled == 1 && h.messageDetailsRetryListeners.cancelled == 1) { "Old callbacks must be cancelled" }
  check(h.messageDetailsAvatarLayoutCallbacks.cancelled == 1) { "AVATAR_BIND_CANCEL_MISSING" }
  check(h.messageDetailsBindTokens[root] !== oldToken) { "Old generation must be invalidated" }
  checks++
 }
 scenario(7, expectedRemoves = 0)
 scenario(7, adapter = true, expectedRemoves = 0)
 scenario(8, expectedRemoves = 1)
 scenario(null, expectedRemoves = 1)
 scenario(0, expectedRemoves = 1)
 scenario(7, saved = 0, expectedRemoves = 1)
 scenario(7, sameHolder = false, expectedRemoves = 1)
 scenario(7, attached = false, expectedRemoves = 1)
 scenario(7, enabled = false, expectedRemoves = 1)
 scenario(7, validTag = false, expectedRemoves = 1)
 scenario(7, sameRoot = false, expectedRemoves = 1)
 val sharedMessage = Message(7)
 val snapshot = Harness()
 val snapshotLabel = View().apply { tag = snapshot.TAG_MESSAGE_DETAILS_VIEW; parent = root }
 snapshot.messageDetailsBindings[snapshotLabel] = Binding(root, holder, sharedMessage.id)
 sharedMessage.id = 8
 snapshot.capture(holder, sharedMessage)
 check(snapshot.removes == 1) { "In-place message mutation must not change saved identity" }
 for (mode in 0..2) {
  val h = Harness()
  h.messageDetailsConfig.enabled = mode != 1
  h.messageDetailsBindStates.set(java.util.ArrayDeque<MessageDetailsBindState>().apply {
   add(MessageDetailsBindState(holder, root, Message(7)))
  })
  h.after(MethodHookParam(failed = mode == 2))
  check(h.messageDetailsBindStates.get() == null) { "Outermost bind must release ThreadLocal" }
  check(h.inserts == if (mode == 0) 1 else 0) { "Only successful enabled bind inserts" }
  check(h.clears == if (mode == 0) 0 else 1) { "Disabled or failed native bind must clean retained label" }
 }
 val outer = MessageDetailsBindState(holder, root)
 val innerMessage = Message(9)
 val postNested = Harness()
 postNested.messageDetailsBindStates.set(java.util.ArrayDeque<MessageDetailsBindState>().apply {
  add(outer); add(MessageDetailsBindState(holder, root, innerMessage))
 })
 postNested.after(MethodHookParam())
 check(outer.message === innerMessage && postNested.inserts == 0 && postNested.clears == 0)
 postNested.after(MethodHookParam())
 check(postNested.inserts == 1 && postNested.insertedMessage === innerMessage)
 check(postNested.messageDetailsBindStates.get() == null)
 println("PASS: native after-hook success/disabled/throwable/nested and mutable-message snapshot")
 println("PASS: production bind capture: " + checks + " identity/cleanup scenarios plus nested bind")

}
`);
function run(args) {
 const r = spawnSync('java', args, {cwd:root, encoding:'utf8', timeout:60000});
 process.stdout.write(r.stdout || ''); process.stderr.write(r.stderr || '');
 if (r.error || r.status !== 0) throw r.error || Error('Rebind regression failed: ' + r.status);
}
const outputJar = path.join(dir, 'rebind.jar');
run(['-Xmx256m','-cp',compiler.join(path.delimiter),'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler','-no-stdlib','-no-reflect','-classpath',stdlib,'-d',outputJar,fixture]);
run(['-cp',[outputJar,stdlib].join(path.delimiter),'RebindKt']);
