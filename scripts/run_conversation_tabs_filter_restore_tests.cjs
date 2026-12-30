// Verbatim reload-delivery JVM checks; not Android/Xposed acceptance.
const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const {spawnSync} = require('node:child_process');
const root = path.resolve(__dirname, '..');
const harness = fs.readFileSync(path.join(__dirname, 'run_global_menu_sidebar_tests.cjs'), 'utf8');
eval(harness.slice(harness.indexOf('const cache ='), harness.indexOf('const source =')).replaceAll('const ', 'var '));
const source = fs.readFileSync(path.join(root, 'app/src/main/java/com/aeonlab/toolkit/hooks/items/conversationtabs/ConversationTabsRuntime.kt'), 'utf8');
function blockAt(text, start) {
  let end = text.indexOf('{', start) + 1, depth = 1;
  if (start < 0 || end === 0) throw Error('Missing production boundary');
  while (depth && end < text.length) {
    const c = text[end++]; if (c === '{') depth++; if (c === '}') depth--;
  }
  if (depth) throw Error('Unbalanced production block');
  return text.slice(start, end);
}
const reloadStart = source.indexOf('    private fun reload()');
let delivery = blockAt(source, source.indexOf('val delivery = Runnable {', reloadStart));
const publish = blockAt(source, source.indexOf('    private fun publish()'));
if (process.argv.includes('--mutate')) {
  const old = 'if (changed || previousTab != filter?.tab)';
  if (!delivery.includes(old)) throw Error('Missing mutation boundary');
  delivery = delivery.replace(old, 'if (changed)');
}
const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'tabs-filter-restore-'));
const file = path.join(dir, 'FilterRestore.kt');
fs.writeFileSync(file, `
import java.util.concurrent.atomic.AtomicLong
enum class ConversationTabKind { ALL, PRIVATE, GROUP }
data class Tab(val id: String, val kind: ConversationTabKind)
data class Config(val enabled: Boolean = true, val showUnreadBadges: Boolean = false,
 val tabs: List<Tab> = listOf(Tab("all", ConversationTabKind.ALL), Tab("private", ConversationTabKind.PRIVATE)))
class ConversationTabFilter(val tab: Tab)
class Owner
class Host(val list: Any = Any())
class Subscription { fun unsubscribe() {} }
class Cache { fun evictAll() {} }
class Main {
 val queue = ArrayDeque<Runnable>()
 fun post(r: Runnable) { queue.add(r) }
 fun drain() { while(queue.isNotEmpty()) queue.removeFirst().run() }
}
object ConversationTabsFeature { const val ID = "tabs" }
object ConversationGroupHomeProjection { fun installTabs(owner: Owner) = true }
object ConversationTabsEmptyFooterGuard { var marks = 0; fun markTabSwitching(list: Any) { marks++ } }
object DexInstallScheduler {
 enum class Stage { BRIDGE }
 fun schedule(id: String, label: String, stage: Stage, action: () -> Boolean) { action() }
}
object Subject {
 val reloadLock = Any(); val revision = AtomicLong(1); val lifecycle = AtomicLong(1)
 val owner = Owner(); var context: Owner? = owner
 val main = Main(); val bitmaps = Cache()
 var pendingDelivery: Runnable? = null
 var account = "test"; var selectedId = "private"; var config = Config()
 var loadedIcons = emptyMap<String, String>(); var compiledFilters = emptyMap<String, ConversationTabFilter>()
 var unreadCounts = emptyMap<String, Int>(); var dbSubscription: Subscription? = null
 var ready = true; var filter: ConversationTabFilter? = null
 val hosts = mutableListOf(Host()); var refreshes = 0
 fun liveHosts() = hosts.toList()
 fun render(host: Host) {}
 fun scheduleUnreadRefresh(immediate: Boolean) {}
 fun requestRefresh() { refreshes++ }
 ${publish}
 fun enqueue(next: Config = config, ticket: Long = revision.get()) {
  val generation = lifecycle.get(); val owner = this.owner
  val nextAccount = "test"; val images = emptyMap<String, String>()
  val filters = next.tabs.associate { it.id to ConversationTabFilter(it) }
  ${delivery}
  pendingDelivery = delivery; main.post(delivery)
 }
 fun test() {
  var checks = 0
  fun expect(v: Boolean, label: String) { checks++; check(v) { label } }
  enqueue()
  expect(refreshes == 0 && filter == null, "delivery must remain asynchronous")
  main.drain()
  expect(filter?.tab?.id == "private", "restore selected PRIVATE filter")
  expect(refreshes == 1, "unchanged config must refresh after null-to-PRIVATE restoration")
  enqueue(); main.drain()
  expect(refreshes == 1, "equal tab rebuilt as a new filter must not cause repeated refresh")
  filter = null
  enqueue(); main.drain()
  expect(refreshes == 2, "second lifecycle restoration must also refresh")
  val before = filter
  enqueue(ticket = revision.get() - 1); main.drain()
  expect(filter === before && refreshes == 2, "stale delivery cannot republish or refresh")
  hosts.clear(); filter = null
  enqueue(); main.drain()
  expect(filter == null && refreshes == 2, "no host must not publish or force a restore refresh")
  hosts.add(Host()); config = config.copy(enabled = false)
  enqueue(); main.drain()
  expect(filter == null && refreshes == 2, "disabled configuration must remain inactive")
  config = Config(); selectedId = "all"
  enqueue(); main.drain()
  expect(filter?.tab?.kind == ConversationTabKind.ALL && refreshes == 3, "ALL restoration preserves selection")
  enqueue(); main.drain()
  expect(refreshes == 3, "unchanged ALL does not refresh repeatedly")
  println("Tab filter restoration: " + checks + " production-delivery checks passed")
 }
}
fun main() = Subject.test()
`);
function run(args) {
 const r = spawnSync('java', args, {cwd: root, encoding: 'utf8', timeout: 60000});
 process.stdout.write(r.stdout || ''); process.stderr.write(r.stderr || '');
 if (r.error || r.status !== 0) throw r.error || Error('Filter restore check failed: ' + r.status);
}
const artifact = path.join(dir, 'restore.jar');
run(['-Xmx256m', '-cp', compiler.join(path.delimiter), 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler', '-no-stdlib', '-no-reflect', '-classpath', stdlib, '-d', artifact, file]);
run(['-cp', [artifact, stdlib].join(path.delimiter), 'FilterRestoreKt']);
