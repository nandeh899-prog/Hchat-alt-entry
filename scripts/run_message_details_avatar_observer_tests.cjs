/* Extracted production callback checks; JVM fixture, not Android acceptance. */
const fs=require('node:fs'),path=require('node:path'),os=require('node:os');
const {spawnSync}=require('node:child_process');
const root=path.resolve(__dirname,'..');
const dep=fs.readFileSync(path.join(__dirname,'run_global_menu_sidebar_tests.cjs'),'utf8');
const {compiler,stdlib}=new Function('fs','path','os',dep.slice(dep.indexOf('const cache ='),dep.indexOf('const source ='))+';return {compiler,stdlib};')(fs,path,os);
const source=fs.readFileSync(path.join(root,'app/src/main/java/com/aeonlab/toolkit/hooks/items/aeonlabextra/AeonLabExtraFeature.kt'),'utf8');
const start=source.indexOf('    private fun observeAvatarDetailsLayout(');
const end=source.indexOf('    private fun observeCardDetailsLayout(',start);
if(start<0||end<0) throw Error('Production avatar observer boundary missing');
let method=source.slice(start,end);
function mutate(marker,replacement) {
 if(!method.includes(marker)) throw Error('Mutation boundary missing: '+marker);
 method=method.replace(marker,replacement);
}
if(process.argv.includes('--mutate-token')) mutate('!isCurrentMessageDetailsBind(currentRoot, token)','false');
if(process.argv.includes('--mutate-root')) mutate('binding.root !== currentRoot','false');
const dir=fs.mkdtempSync(path.join(os.tmpdir(),'avatar-observer-'));
const file=path.join(dir,'Observer.kt');
fs.writeFileSync(file,`
open class View { var parent:View?= null }
class TextView:View()
class Config(var enabled:Boolean=true)
data class Binding(val root:View,val holder:Any?,val nativeTimeLabel:View?,val details:String,val nativeMessage:Any?)
class Callbacks {
 var action:((View,TextView)->Unit)?= null
 var anchor:View?= null
 fun observeHostGeometry(root:View,label:TextView,anchor:View,action:(View,TextView)->Unit) {
  this.anchor=anchor; this.action=action
 }
}
class Harness {
 val messageDetailsConfig=Config()
 val messageDetailsAvatarLayoutCallbacks=Callbacks()
 val messageDetailsBindings=mutableMapOf<TextView,Binding>()
 val tokens=mutableMapOf<View,Any>()
 var inserts=0
 var failures=0
 var throwInsert=false
 var lastLabel:TextView?= null
 var lastMessage:Any?= null
 fun messageDetailsBindToken(root:View)=tokens.getOrPut(root) { Any() }
 fun isCurrentMessageDetailsBind(root:View,token:Any)=tokens[root]===token
 fun insertMessageDetailsLabel(root:View,time:View?,holder:Any,details:String,preferredLabel:TextView,nativeMessage:Any?) {
  if(throwInsert) error("injected insert failure")
  inserts++; lastLabel=preferredLabel; lastMessage=nativeMessage
 }
 fun logger(text:String,failure:Throwable) { failures++ }
 ${method}
 fun observe(root:View,label:TextView,anchor:View)=observeAvatarDetailsLayout(root,label,anchor)
}
fun main() {
 val root=View(); val label=TextView().apply { parent=root }; val anchor=View()
 val message=Any(); val holder=Any()
 fun binding(r:View=root,h:Any?=holder)=Binding(r,h,null,"details",message)
 fun fixture():Harness=Harness().apply { messageDetailsBindings[label]=binding(); observe(root,label,anchor) }
 fun Harness.fire() { messageDetailsAvatarLayoutCallbacks.action!!(root,label) }
 val valid=fixture(); check(valid.messageDetailsAvatarLayoutCallbacks.anchor===anchor)
 valid.fire()
 check(valid.inserts==1 && valid.lastLabel===label && valid.lastMessage===message) { "CURRENT_BINDING_NOT_REINSERTED" }
 val disabled=fixture(); disabled.messageDetailsConfig.enabled=false; disabled.fire()
 check(disabled.inserts==0) { "DISABLED_CALLBACK_INSERTED" }
 val stale=fixture(); stale.tokens[root]=Any(); stale.fire()
 check(stale.inserts==0) { "STALE_AVATAR_CALLBACK_INSERTED" }
 val missing=fixture(); missing.messageDetailsBindings.clear(); missing.fire()
 check(missing.inserts==0) { "MISSING_BINDING_INSERTED" }
 val wrong=fixture(); wrong.messageDetailsBindings[label]=binding(View()); wrong.fire()
 check(wrong.inserts==0) { "FOREIGN_ROOT_CALLBACK_INSERTED" }
 val noHolder=fixture(); noHolder.messageDetailsBindings[label]=binding(h=null); noHolder.fire()
 check(noHolder.inserts==0) { "MISSING_HOLDER_INSERTED" }
 val detached=fixture(); label.parent=null; detached.fire(); label.parent=root
 check(detached.inserts==0) { "DETACHED_LABEL_INSERTED" }
 val failing=fixture(); failing.throwInsert=true; failing.fire()
 check(failing.inserts==0 && failing.failures==1) { "CALLBACK_FAILURE_NOT_REPORTED" }
 println("PASS: 8 production avatar observer callback identity/lifecycle/error scenarios")
}
`);
try {
 const jar=path.join(dir,'observer.jar');
 for(const args of [
  ['-Xmx256m','-cp',compiler.join(path.delimiter),'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler','-no-stdlib','-no-reflect','-classpath',stdlib,'-d',jar,file],
  ['-cp',[jar,stdlib].join(path.delimiter),'ObserverKt']
 ]) {
  const result=spawnSync('java',args,{cwd:root,encoding:'utf8',timeout:60000});
  process.stdout.write(result.stdout||'');process.stderr.write(result.stderr||'');
  if(result.error||result.status!==0) throw result.error||Error('Avatar observer callback regression failed: '+result.status);
 }
} finally { fs.rmSync(dir,{recursive:true,force:true}); }
