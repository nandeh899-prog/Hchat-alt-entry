const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const {spawnSync} = require('node:child_process');
const root = path.resolve(__dirname, '..');
const harness = fs.readFileSync(path.join(__dirname, 'run_global_menu_sidebar_tests.cjs'), 'utf8');
eval(harness.slice(harness.indexOf('const cache ='), harness.indexOf('const source =')).replaceAll('const ', 'var '));
const source = fs.readFileSync(path.join(root, 'app/src/main/java/com/aeonlab/toolkit/hooks/items/theme/ThemeFeature.kt'), 'utf8');
const start = source.indexOf('    private fun scheduleSettleReRecord710()');
const end = source.indexOf('    private fun ensurePageImageHosts(', start);
if (start < 0 || end < 0) throw Error('Production method boundary missing');
let methods = source.slice(start, end);
if (process.argv.includes('--mutate')) {
  const guard = '.filter { (host, _) -> !inChatTree1088(host) && !chatPausedDecors1088.contains(host.rootView) }';
  if (!methods.includes(guard)) throw Error('Mutation target missing');
  methods = methods.replace(guard, '');
}
const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'theme-settle-chat-'));
fs.writeFileSync(path.join(dir, 'Check.kt'), `
class View(val rootView: Any = Any(), val chat: Boolean = false)
class Image(var drift: Int = 0) {
 var writes = 0
 fun driftNow() = drift
 fun forceReRecord(): Boolean { writes++; return true }
}
class Flag { fun get() = false }
class Handler {
 val queue = ArrayList<Runnable>()
 fun removeCallbacks(r: Runnable) { queue.remove(r) }
 fun postDelayed(r: Runnable, delay: Long) { queue.add(r) }
 fun next() { queue.removeAt(0).run() }
}
object SystemClock { fun uptimeMillis() = 10000L }
object HLog { fun i(s: String) {} }
object Subject {
 val homeImageDrawables = linkedMapOf<View, Image>()
 val chatPausedDecors1088 = hashSetOf<Any>()
 val mainHandler = Handler()
 var settleReRecordRunnable: Runnable? = null
 var wallpaperHidden = false
 val settingsLikeHidden710 = Flag()
 var settleReRecordCount710 = 0
 var settleReRecordLogAt710 = 0L
 const val TAG = "test"
 const val SETTLE_RERECORD_DELAY_MS = 700L
 const val SETTLE_RERECORD_RETRY_MS = 200L
 const val SETTLE_RERECORD_MAX_RETRY = 5
 fun inChatTree1088(v: View) = v.chat
 ${methods}
 fun schedule() = scheduleSettleReRecord710()
 fun reset() {
  homeImageDrawables.clear(); chatPausedDecors1088.clear()
  mainHandler.queue.clear(); settleReRecordRunnable = null; wallpaperHidden = false
 }
}
fun main() {
 val s = Subject
 val host = View()
 val image = Image()
 s.homeImageDrawables[host] = image
 s.schedule()
 s.chatPausedDecors1088.add(host.rootView)
 s.mainHandler.next()
 check(image.writes == 0 && s.mainHandler.queue.isEmpty()) { "queued task rewrote a chat-protected window" }
 check(s.settleReRecordRunnable == null)
 s.chatPausedDecors1088.clear()
 s.schedule(); s.mainHandler.next()
 check(image.writes == 1) { "home recording did not resume" }
 s.reset()
 val busyHost = View(); val busy = Image(8)
 s.homeImageDrawables[busyHost] = busy
 s.schedule(); s.mainHandler.next()
 check(s.mainHandler.queue.size == 1)
 s.chatPausedDecors1088.add(busyHost.rootView)
 s.mainHandler.next()
 check(busy.writes == 0 && s.mainHandler.queue.isEmpty()) { "retry ignored chat protection" }
 s.reset()
 val protectedHost = View(); val protectedImage = Image(99)
 val homeHost = View(); val homeImage = Image()
 val chatHost = View(chat = true); val chatImage = Image()
 s.homeImageDrawables[protectedHost] = protectedImage
 s.homeImageDrawables[homeHost] = homeImage
 s.homeImageDrawables[chatHost] = chatImage
 s.chatPausedDecors1088.add(protectedHost.rootView)
 s.schedule(); s.mainHandler.next()
 check(homeImage.writes == 1 && protectedImage.writes == 0 && chatImage.writes == 0) { "per-window isolation failed" }
 s.reset()
 val moving = Image(5); s.homeImageDrawables[View()] = moving
 s.schedule()
 repeat(6) { s.mainHandler.next() }
 check(moving.writes == 0 && s.mainHandler.queue.isEmpty()) { "retry bound changed" }
 s.reset()
 val hidden = Image(); s.homeImageDrawables[View()] = hidden; s.wallpaperHidden = true
 s.schedule(); s.mainHandler.next()
 check(hidden.writes == 0)
 println("Theme settle: queued/retry protection, home recovery, window isolation, chat-tree exclusion, retry bound and hidden-wallpaper checks passed")
}
`);
for (const args of [
 ['-Xmx256m', '-cp', compiler.join(path.delimiter), 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler', '-no-stdlib', '-no-reflect', '-classpath', stdlib, '-d', path.join(dir, 'check.jar'), path.join(dir, 'Check.kt')],
 ['-cp', [path.join(dir, 'check.jar'), stdlib].join(path.delimiter), 'CheckKt']
]) {
 const r = spawnSync('java', args, {cwd: root, encoding: 'utf8', timeout: 60000});
 process.stdout.write(r.stdout || ''); process.stderr.write(r.stderr || '');
 if (r.error || r.status !== 0) process.exit(r.status || 1);
}
