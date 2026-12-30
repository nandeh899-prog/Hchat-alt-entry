/* Production scheduler diagnostic. Model evidence only; not device rendering. */
const fs = require('node:fs'), path = require('node:path'), os = require('node:os');
const {spawnSync} = require('node:child_process');
const root = path.resolve(__dirname, '..');
const dep = fs.readFileSync(path.join(__dirname, 'run_global_menu_sidebar_tests.cjs'), 'utf8');
const {compiler, stdlib} = new Function('fs','path','os', dep.slice(dep.indexOf('const cache ='), dep.indexOf('const source =')) + '; return {compiler,stdlib};')(fs,path,os);
const source = fs.readFileSync(path.join(root, 'app/src/main/java/com/aeonlab/toolkit/hooks/items/aeonlabextra/AeonLabExtraFeature.kt'), 'utf8');
function take(start, end) {
 const a = source.indexOf(start), b = source.indexOf(end, a);
 if (a < 0 || b < 0) throw Error('Missing production boundary: ' + start);
 return source.slice(a,b);
}
let method = take('    private fun scheduleAvatarDetailsPosition(', '    private fun layoutAvatarDetailsLabelNow(');
const enumText = take('    private enum class AvatarPositionResult {', '\n    private val prefs');
const limit = source.match(/private const val MESSAGE_DETAILS_POSITION_MAX_RETRY = (\d+)/);
if (!limit) throw Error('Retry limit missing');
if (process.argv.includes('--mutate')) {
 const original = 'if (attempt < MESSAGE_DETAILS_POSITION_MAX_RETRY)';
 if (!method.includes(original)) throw Error('Mutation target missing');
 method = method.replaceAll(original, 'if (false)');
}
if (process.argv.includes('--mutate-visible')) {
 const marker='val waitForAbove = position == AeonLabExtraSettings.POSITION_AVATAR_ABOVE && !target.hidden';
 if(!method.includes(marker)) throw Error('Visibility mutation boundary missing');
 method=method.replace(marker,'val waitForAbove = false');
}
if (process.argv.includes('--mutate-fallback')) {
 const marker='!waitForAbove && attempt >= 2';
 if(!method.includes(marker)) throw Error('Fallback mutation boundary missing');
 method=method.replace(marker,'attempt >= 2');
}
const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'avatar-schedule-'));
const file = path.join(dir, 'Schedule.kt');
fs.writeFileSync(file, `
open class View {
 var visibility=INVISIBLE
 companion object { const val VISIBLE=0; const val INVISIBLE=4 }
}
class RelativeLayout: View()
class TextView: View()
object AeonLabExtraSettings { const val POSITION_AVATAR_ABOVE="above" }
class AvatarDetailsAnchor(val parent: RelativeLayout, val hidden:Boolean=false)
class Queue {
 val actions=java.util.ArrayDeque<() -> Unit>()
 var alive=true
 fun schedule(label: TextView,parent: RelativeLayout,action: () -> Unit):Boolean {
  if(!alive) return false
  actions.add(action); return true
 }
 fun drain() { var n=0; while(actions.isNotEmpty()) { check(n++ < 20); actions.removeFirst().invoke() } }
}
class Harness {
 ${enumText}
 val messageDetailsPositionListeners=Queue()
 val MESSAGE_DETAILS_POSITION_MAX_RETRY=${limit[1]}
 var current=true
 var calls=0
 var layouts=0
 var removes=0
 var restores=0
 val fallbacks=mutableListOf<Boolean>()
 private var result=AvatarPositionResult.NEEDS_LAYOUT
 fun stable() { result=AvatarPositionResult.STABLE }
 fun unavailable() { result=AvatarPositionResult.UNAVAILABLE }
 fun messageDetailsBindToken(root: View)=root
 fun isCurrentMessageDetailsLabel(label:TextView,root:View,parent:RelativeLayout,token:Any)=current
 private fun positionAvatarDetailsLabel(label:TextView,root:View,target:AvatarDetailsAnchor,content:View?,position:String,gap:Int,isSelf:Boolean,fallback:Boolean):AvatarPositionResult {
  calls++; fallbacks.add(fallback); return result
 }
 fun layoutAvatarDetailsLabelNow(label:TextView,parent:RelativeLayout) { layouts++ }
 fun removeMessageDetailsLabel(label:TextView) { removes++ }
 fun restoreAvatarDetailsSpacingsAround(root:View) { restores++ }
 ${method}
 fun begin(label:TextView,position:String="above",hidden:Boolean=false):Boolean = scheduleAvatarDetailsPosition(label,View(),AvatarDetailsAnchor(RelativeLayout(),hidden),View(),position,4,false,0)
}
fun main() {
 val pending=Harness(); val label=TextView()
 check(pending.begin(label)); pending.messageDetailsPositionListeners.drain()
 check(pending.calls==${Number(limit[1])+1}) { "Retry count changed: "+pending.calls }
 check(label.visibility==View.INVISIBLE && pending.layouts==0) { "ABOVE_PENDING_VISIBLE" }
 check(pending.fallbacks.all { !it }) { "ABOVE_FALLBACK_ENABLED" }
 for(hidden in listOf(false,true)) {
  val legacy=Harness(); val legacyLabel=TextView()
  check(legacy.begin(legacyLabel,if(hidden) "above" else "below",hidden))
  legacy.messageDetailsPositionListeners.drain()
  check(legacyLabel.visibility==View.VISIBLE && legacy.layouts==legacy.calls) { "Legacy visibility changed" }
  check(legacy.fallbacks.take(2).all { !it } && legacy.fallbacks.drop(2).all { it }) { "Legacy fallback changed" }
 }
 println("PASS MODEL: pending visible-avatar above stays hidden without fallback; legacy scheduler paths retained")
 val stale=Harness(); stale.current=false; val staleLabel=TextView()
 check(stale.begin(staleLabel)); stale.messageDetailsPositionListeners.drain()
 check(stale.calls==0 && stale.layouts==0 && staleLabel.visibility==View.INVISIBLE)
 val missing=Harness(); missing.unavailable(); val missingLabel=TextView()
 check(missing.begin(missingLabel)); missing.messageDetailsPositionListeners.drain()
 check(missing.calls==${Number(limit[1])+1} && missing.removes==1 && missing.restores==1)
 check(missingLabel.visibility==View.INVISIBLE)
 val stable=Harness(); stable.stable(); val stableLabel=TextView()
 check(stable.begin(stableLabel)); stable.messageDetailsPositionListeners.drain()
 check(stable.calls==1 && stable.layouts==1 && stableLabel.visibility==View.VISIBLE)
 val dead=Harness(); dead.messageDetailsPositionListeners.alive=false
 check(!dead.begin(TextView()) && dead.calls==0)
 println("PASS: production scheduler diagnostic and stale/unavailable/stable/dead-observer boundaries")
}
`);
try {
 for (const args of [
  ['-Xmx256m','-cp',compiler.join(path.delimiter),'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler','-no-stdlib','-no-reflect','-classpath',stdlib,'-d',path.join(dir,'schedule.jar'),file],
  ['-cp',[path.join(dir,'schedule.jar'),stdlib].join(path.delimiter),'ScheduleKt']
 ]) {
  const r = spawnSync('java',args,{cwd:root,encoding:'utf8',timeout:60000});
  process.stdout.write(r.stdout || ''); process.stderr.write(r.stderr || '');
  if(r.error || r.status !== 0) throw r.error || Error('Scheduler diagnostic failed: '+r.status);
 }
} finally { fs.rmSync(dir,{recursive:true,force:true}); }
