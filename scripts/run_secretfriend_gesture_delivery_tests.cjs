const fs = require('node:fs'), path = require('node:path'), os = require('node:os');
const {spawnSync} = require('node:child_process');
const root = path.resolve(__dirname, '..');
const harness = fs.readFileSync(path.join(__dirname, 'run_global_menu_sidebar_tests.cjs'),'utf8');
eval(harness.slice(harness.indexOf('const cache ='),harness.indexOf('const source =')).replaceAll('const ','var '));
const source = fs.readFileSync(path.join(root,'app/src/main/java/com/aeonlab/toolkit/hooks/items/secretfriend/SecretFriendGesture.kt'),'utf8');
const methods = source.slice(source.indexOf('    private fun attachTitle('),source.indexOf('    private fun toggleVisibility('));
let fallback = source.split(String.fromCharCode(10)).find(line => line.includes('if (event.actionMasked == MotionEvent.ACTION_DOWN) attachTitle(title)'))?.trim();
if (!fallback || !methods) throw Error('Production gesture boundaries missing');
if (process.argv.includes('--mutate-no-attach')) fallback = '';
const dir = fs.mkdtempSync(path.join(os.tmpdir(),'sf-delivery-'));
const fixture = path.join(dir,'Delivery.kt');
fs.writeFileSync(fixture, `
import java.lang.ref.WeakReference
object SystemClock { var now = 1000L; fun uptimeMillis() = now }
class Looper { companion object { fun getMainLooper() = Looper() } }
class Handler(looper: Looper) {
 companion object {
  val tasks = mutableListOf<Pair<Long,Runnable>>()
  fun advance(delta: Long) {
   SystemClock.now += delta
   while (true) {
    val next = tasks.firstOrNull { it.first <= SystemClock.now } ?: break
    tasks.remove(next); next.second.run()
   }
  }
 }
 fun postDelayed(task: Runnable, delay: Long) { tasks += (SystemClock.now + delay) to task }
 fun removeCallbacks(task: Runnable) { tasks.removeAll { it.second === task } }
}
class MotionEvent(val actionMasked: Int, val eventTime: Long = SystemClock.now) {
 companion object { const val ACTION_DOWN=0; const val ACTION_UP=1; const val ACTION_CANCEL=3 }
}
open class View {
 var longClick: (() -> Boolean)? = null
 var touch: ((View, MotionEvent) -> Boolean)? = null
 fun setOnLongClickListener(callback: () -> Boolean) { longClick = callback }
 fun setOnTouchListener(callback: (View,MotionEvent) -> Boolean) { touch = callback }
}
class TextView: View() { val text = "微信" }
object SecretFriendPrefs { var enabled=true; fun getBool(key: String, default: Boolean) = enabled }
object SecretFriendKeys { const val SF_TRIPLE_TAP="gesture"; const val DEFAULT_TRIPLE_TAP=true }
object SecretFriendLog { fun i(text: String) {} }
class Fixture {
 private val TAG="test"
 private val LONG_PRESS_MS=2000L
 private val DOUBLE_TAP_WINDOW_MS=500L
 private val main=Handler(Looper.getMainLooper())
 private var titleRef: WeakReference<TextView>?= null
 private var longTask: Runnable?= null
 private var pressed=false
 private var tapCount=0
 private var lastTapAt=0L
 private var lastEventTime=-1L
 private var lastEventAction=-1
 private var lastEventView: WeakReference<View>?= null
 var toggles=0
 private fun toggleVisibility() { toggles++ }
 ${methods}
 fun deliver(title: TextView, action: Int) {
  val event = MotionEvent(action)
  ${fallback}
  onTouch(title,event)
  title.touch?.invoke(title,event)
 }
 fun nativeLong(title: TextView) {
  if (title.longClick?.invoke() != true) deliver(title,MotionEvent.ACTION_CANCEL)
 }
}
fun main() {
 var checks=0
 fun scenario(test: (Fixture,TextView) -> Unit) {
  Handler.tasks.clear(); SystemClock.now=1000L; SecretFriendPrefs.enabled=true
  test(Fixture(),TextView()); checks++
 }
 scenario { f,t ->
  f.deliver(t,0); Handler.advance(500); f.nativeLong(t)
  Handler.advance(1499); check(f.toggles==0)
  Handler.advance(1); check(f.toggles==1)
  Handler.advance(2000); f.deliver(t,1); check(f.toggles==1)
 }
 scenario { f,t ->
  f.deliver(t,0); Handler.advance(300); f.deliver(t,1)
  Handler.advance(2500); check(f.toggles==0)
 }
 scenario { f,t ->
  f.deliver(t,0); Handler.advance(100); f.deliver(t,1)
  Handler.advance(100); f.deliver(t,0); check(f.toggles==1)
  Handler.advance(3000); f.deliver(t,1); check(f.toggles==1)
 }
 scenario { f,t ->
  f.deliver(t,0); Handler.advance(700); f.deliver(t,3)
  Handler.advance(2500); check(f.toggles==0)
 }
 scenario { f,t ->
  SecretFriendPrefs.enabled=false; f.deliver(t,0)
  Handler.advance(2500); f.deliver(t,1); check(f.toggles==0)
 }
 scenario { f,t ->
  f.deliver(t,0); Handler.advance(2000); check(f.toggles==1); f.deliver(t,1)
  Handler.advance(1000); f.deliver(t,0); Handler.advance(2000); check(f.toggles==2)
 }
 println("Gesture delivery: $checks production-method scenarios passed")
}
`);
function run(args) {
 const r=spawnSync('java',args,{cwd:root,encoding:'utf8',timeout:60000,stdin:'ignore'});
 process.stdout.write(r.stdout||''); process.stderr.write(r.stderr||'');
 if(r.error || r.status!==0) throw r.error||Error('Gesture test failed: '+r.status);
}
const artifact=path.join(dir,'delivery.jar');
run(['-Xmx256m','-cp',compiler.join(path.delimiter),'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler','-no-stdlib','-no-reflect','-classpath',stdlib,'-d',artifact,fixture]);
run(['-cp',[artifact,stdlib].join(path.delimiter),'DeliveryKt']);
