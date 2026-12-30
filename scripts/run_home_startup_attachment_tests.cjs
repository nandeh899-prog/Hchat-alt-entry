const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const {spawnSync} = require('node:child_process');
const root = path.resolve(__dirname, '..');
const harness = fs.readFileSync(path.join(__dirname, 'run_global_menu_sidebar_tests.cjs'), 'utf8');
eval(harness.slice(harness.indexOf('const cache ='), harness.indexOf('const source =')).replaceAll('const ', 'var '));
const source = fs.readFileSync(path.join(root, 'app/src/main/java/com/aeonlab/toolkit/hooks/items/homelistcard/HomeListCardFeature.kt'), 'utf8');
function block(signature) {
  const start = source.indexOf(signature);
  if (start < 0) throw Error('Missing production method: ' + signature);
  let end = source.indexOf('{', start) + 1, depth = 1;
  while (depth && end < source.length) {
    const c = source[end++];
    if (c === '{') depth++;
    if (c === '}') depth--;
  }
  if (depth) throw Error('Unbalanced method');
  return source.slice(start, end);
}
let install = block('    fun install()');
let recover = block('    private fun attachAlreadyResumedActivities()');
const sync = block('    private fun syncResumedActivity(');
if (process.argv.includes('--mutate-recovery')) install = install.replace('attachAlreadyResumedActivities()', 'Unit');
if (process.argv.includes('--mutate-paused')) recover = recover.replace('if (KavaReflector.readField(record, "paused") != false) return@forEach', 'if (false) return@forEach');
if (!block('    private fun syncActivity(').includes('controllers.getOrPut(activity)')) throw Error('Production controller reuse missing');
const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'home-startup-'));
const fixture = path.join(dir, 'Startup.kt');
fs.writeFileSync(fixture, `
package android.app
import java.lang.reflect.Method
class Activity(val kind: String, val isFinishing: Boolean = false, val isDestroyed: Boolean = false)
class Record(val activity: Any?, val paused: Any?)
class MissingState(val activity: Activity)
class ActivityThread {
 var mActivities: Any? = linkedMapOf<Any, Any?>()
 companion object {
  var instance: ActivityThread? = ActivityThread()
  @JvmStatic fun currentActivityThread(): ActivityThread? = instance
 }
}
object KavaReflector {
 var fail = false
 fun findDeclaredMethod(clazz: Class<*>, name: String): Method? {
  if (fail) error("reflection unavailable")
  return clazz.getDeclaredMethod(name).apply { isAccessible = true }
 }
 fun readField(receiver: Any, name: String): Any? =
  runCatching { receiver.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(receiver) }.getOrNull()
}
object HLog { var errors = 0; fun e(tag: String, error: Throwable) { errors++ } }
class Api { var activity: Activity? = null; fun currentActivity() = activity }
object WeChatApis { val api = Api(); fun currentActivity(): Api? = api }
class Handler {
 val queue = ArrayList<() -> Unit>()
 fun post(run: () -> Unit) { queue.add(run) }
 fun drain() { while (queue.isNotEmpty()) queue.removeAt(0).invoke() }
}
class Prefs { fun registerOnSharedPreferenceChangeListener(listener: Any) {} }
class Application { var registered = false; fun registerActivityLifecycleCallbacks(callbacks: Any) { registered = true } }
class Subject {
 var active = true
 val prefs = Prefs()
 val prefListener = Any()
 val application: Application? = Application()
 val activityCallbacks = Any()
 val config = Any()
 val mainHandler = Handler()
 val attached = linkedSetOf<Activity>()
 var updates = 0
 fun installListMenuPopupHooks() {}
 fun installMeProfileTouchHook() {}
 fun isLauncherActivity(a: Activity) = a.kind == "launcher"
 fun isContactProfileActivity(a: Activity) = a.kind == "contact"
 fun syncActivity(a: Activity, cfg: Any) { attached.add(a); updates++ }
 fun syncContactProfileActivity(a: Activity, cfg: Any) { attached.add(a); updates++ }
 ${install}
 ${sync}
 ${recover}
}
fun main() {
 var checks = 0
 fun expect(value: Boolean, name: String) { checks++; check(value) { "Startup check " + checks + ": " + name } }
 val launcher = Activity("launcher")
 val contact = Activity("contact")
 val paused = Activity("launcher")
 val destroyed = Activity("launcher", isDestroyed = true)
 val finishing = Activity("contact", isFinishing = true)
 val other = Activity("chat")
 val unknown = Activity("launcher")
 val records = linkedMapOf<Any, Any?>(
  1 to Record(launcher, false), 2 to Record(contact, false),
  3 to Record(paused, true), 4 to Record(destroyed, false),
  5 to Record(finishing, false), 6 to Record(other, false),
  7 to MissingState(unknown), 8 to null, 9 to Record("not activity", false),
  10 to Record(Activity("launcher"), null)
 )
 ActivityThread.instance!!.mActivities = records
 WeChatApis.api.activity = null
 val late = Subject()
 late.install()
 expect(late.application!!.registered, "register lifecycle before bootstrap")
 expect(late.attached.isEmpty(), "bootstrap is posted to main")
 late.mainHandler.drain()
 expect(launcher in late.attached && contact in late.attached, "recover already resumed pages without new resume")
 expect(paused !in late.attached, "exclude paused activity")
 expect(destroyed !in late.attached && finishing !in late.attached, "exclude destroyed/finishing")
 expect(other !in late.attached && unknown !in late.attached, "exclude unsupported/unknown lifecycle")
 expect(late.attached.size == 2, "no invalid record attachment")
 late.install()
 late.mainHandler.drain()
 expect(late.attached.size == 2, "repeat recovery does not add controllers")
 val stopped = Subject()
 stopped.install()
 stopped.active = false
 stopped.mainHandler.drain()
 expect(stopped.attached.isEmpty(), "destroy before posted bootstrap")
 WeChatApis.api.activity = launcher
 val tracked = Subject()
 tracked.install()
 tracked.mainHandler.drain()
 expect(tracked.attached == setOf(launcher), "preserve tracked current path")
 WeChatApis.api.activity = destroyed
 val stale = Subject()
 stale.install()
 stale.mainHandler.drain()
 expect(stale.attached == setOf(launcher, contact), "invalid tracked activity uses snapshot")
 WeChatApis.api.activity = null
 ActivityThread.instance = null
 val noThread = Subject()
 noThread.install()
 noThread.mainHandler.drain()
 expect(noThread.attached.isEmpty(), "absent thread is safe")
 KavaReflector.fail = true
 val failed = Subject()
 failed.install()
 failed.mainHandler.drain()
 expect(failed.attached.isEmpty() && HLog.errors == 1, "reflection failure is contained and logged")
 KavaReflector.fail = false
 ActivityThread.instance = ActivityThread()
 ActivityThread.instance!!.mActivities = "wrong shape"
 val wrong = Subject()
 wrong.install()
 wrong.mainHandler.drain()
 expect(wrong.attached.isEmpty(), "unknown records shape is safe")
 println("Home startup attachment: " + checks + " production-method checks passed")
}
`);
function run(args) {
 const r = spawnSync('java', args, {cwd: root, encoding: 'utf8', timeout: 60000, stdin: 'ignore'});
 process.stdout.write(r.stdout || '');
 process.stderr.write(r.stderr || '');
 if (r.error || r.status !== 0) throw r.error || Error('Startup JVM check failed: ' + r.status);
}
const artifactPath = path.join(dir, 'startup.jar');
run(['-Xmx256m', '-cp', compiler.join(path.delimiter), 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler', '-no-stdlib', '-no-reflect', '-classpath', stdlib, '-d', artifactPath, fixture]);
run(['-cp', [artifactPath, stdlib].join(path.delimiter), 'android.app.StartupKt']);
