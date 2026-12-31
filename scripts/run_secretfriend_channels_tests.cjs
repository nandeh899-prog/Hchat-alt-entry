const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const {spawnSync} = require('node:child_process');
const root = path.resolve(__dirname, '..');
const harness = fs.readFileSync(path.join(__dirname, 'run_global_menu_sidebar_tests.cjs'), 'utf8');
eval(harness.slice(harness.indexOf('const cache ='), harness.indexOf('const source =')).replaceAll('const ', 'var '));
const dir = fs.mkdtempSync(path.join(os.tmpdir(),'sf-channels-'));
const pkg = 'com.aeonlab.toolkit.hooks.items.secretfriend';
const sources = ['SecretFriendNotify','SecretFriendDetailLikes','SecretFriendRowNotify','SecretFriendMoments','SecretFriendHostNames'].map(n =>
 path.join(root,'app/src/main/java',pkg.replaceAll('.','/'),n+'.kt'));
function put(n,s) {
 const p = path.join(dir,n+'.kt'); fs.writeFileSync(p,s); sources.push(p);
}
put('Hook',`package com.aeonlab.toolkit.xposed.compat
open class XC_MethodHook {
 class MethodHookParam(val args:Array<Any?>, var result:Any?)
 open fun beforeHookedMethod(param:MethodHookParam) {}
 open fun afterHookedMethod(param:MethodHookParam) {}
}`);
put('Reflect',`package com.aeonlab.toolkit.utils
import java.lang.reflect.*
object KavaReflector {
 fun readField(f:Field,r:Any?)=f.get(r)
 fun declaredMethods(c:Class<*>)=c.declaredMethods.toList()
 fun declaredFields(c:Class<*>)=c.declaredFields.toList()
 fun isStatic(m:Member)=Modifier.isStatic(m.modifiers)
 fun isAbstract(m:Method)=Modifier.isAbstract(m.modifiers)
 fun findMethodRecursive(c:Class<*>,n:String):Method?=c.methods.firstOrNull{it.name==n && it.parameterCount==0}
 fun invoke(m:Method?,r:Any?)=m?.invoke(r)
}`);
put('Like',`package f64
class ya5(val d:String)`);
put('Detail',`package com.tencent.mm.plugin.sns.ui
class SnsCommentDetailUI { fun p7(items:List<*>,refresh:Boolean)=items.isNotEmpty() }`);
put('NotifyLogger',`package com.aeonlab.toolkit.utils
object HLog { val entries=mutableListOf<String>(); fun i(s:String){entries.add(s)} }`);
put('NotifyCommand',`package f64
class x3`);
put('NotifyHost',`package com.tencent.mm.booter.notification
class q {
 companion object {
  @JvmStatic fun d(owner:q,id:String,body:String,type:Int,flags:Int,revoke:Boolean) {}
  @JvmStatic fun d(owner:q,id:String,body:String,type:Int,flags:Int) {}
 }
}
class w {
 fun g(mid:Long,id:String,nick:String,body:String,avatar:String,data:Map<String,String>,cmd:f64.x3) {}
 fun g(mid:Long,id:String,nick:String,body:String,avatar:String,data:Map<String,String>,cmd:String) {}
}`);
put('Base',`package z74
open class y0 { fun b(e:Int,s:y0,t:Any) {} }
class Other:y0()`);
put('Storage',`package com.tencent.mm.storage
class n4
class l4
class v4:z74.y0()`);
put('Model',`package th3
open class Author(private val name:String) { fun getUserName()=name }
class p(name:String):Author(name)`);
put('Item',`package vh3
class a(val d:th3.p?)
class Unrelated(val d:th3.p)`);
put('List',`package com.tencent.mm.plugin.mvvmlist
class MvvmList { fun d(input:List<Any?>):List<Any?> = input }`);
put('Main',`package ${pkg}
import com.aeonlab.toolkit.xposed.compat.XC_MethodHook
import com.aeonlab.toolkit.xposed.compat.XC_MethodHook.MethodHookParam
import java.lang.reflect.Method
object SecretFriendLog {
 fun i(s:String) {}
 fun w(s:String) { error(s) }
 fun e(s:String,t:Throwable) { throw AssertionError(s,t) }
}
object SecretFriendKeys { const val SF_DEBUG_SQL="debug" }
object SecretFriendPrefs { fun getBool(k:String,b:Boolean)=b }
object SecretFriendState {
 enum class Surface { CONVERSATIONS,MOMENTS,NOTIFY }
 var shown=false
 var enabled=true
 var surface=true
 fun masterOn()=enabled
 fun isTemporarilyShown()=shown
 fun active()=enabled && !shown
 fun surfaceOn(s:Surface)=enabled && surface
 fun hidden()=setOf("hidden")
 fun isHiddenNow(t:String)=active() && t in hidden()
}
object SecretFriendHooks {
 val callbacks=mutableMapOf<Method,XC_MethodHook>()
 var ambiguous=false
 fun loadClass(cl:ClassLoader,n:String):Class<*>? {
  if(ambiguous && n=="com.tencent.mm.storage.n4") return com.tencent.mm.storage.v4::class.java
  if(ambiguous && n=="lp4.b") return vh3.a::class.java
  if(ambiguous && n=="jp4.p") return th3.p::class.java
  return runCatching { cl.loadClass(n) }.getOrNull()
 }
 fun hook(m:Method,h:XC_MethodHook):Boolean { callbacks[m]=h; return true }
}
fun main() {
 val cl=SecretFriendHooks::class.java.classLoader
 SecretFriendHooks.ambiguous=true
 check(runCatching { SecretFriendRowNotify.install(cl) }.exceptionOrNull() is IllegalStateException)
 check(runCatching { SecretFriendMoments.install(cl) }.exceptionOrNull() is IllegalStateException)
 check(SecretFriendHooks.callbacks.isEmpty())
 SecretFriendHooks.ambiguous=false
 SecretFriendRowNotify.install(cl)
 SecretFriendMoments.install(cl)
 val hooks=SecretFriendHooks.callbacks
 check(hooks.size==2)
 SecretFriendDetailLikes.install(cl)
 val detail=hooks.entries.single{it.key.name=="p7"}.value
 val a=f64.ya5("hidden");val b=f64.ya5("other")
 val original=listOf(a,b,a,"unknown")
 fun render(src:List<*>):Any? {
  val args=arrayOf<Any?>(src,true)
  detail.beforeHookedMethod(MethodHookParam(args,null))
  check(args[1]==true)
  return args[0]
 }
 check(render(original)==listOf(b,"unknown") && original.size==4)
 check(render(listOf(a))==emptyList<Any>())
 val clean=listOf(b);check(render(clean)===clean)
 SecretFriendState.shown=true;check(render(original)===original);SecretFriendState.shown=false
 SecretFriendState.surface=false;check(render(original)===original);SecretFriendState.surface=true
 SecretFriendState.enabled=false;check(render(original)===original);SecretFriendState.enabled=true
 check(render(original)==listOf(b,"unknown"))
 println("PASS detail likes: mixed, all hidden, identity, bypass, restore")
 val row=hooks.entries.single{it.key.declaringClass==z74.y0::class.java && it.key.name=="b"}.value
 val sns=hooks.entries.single{it.key.name=="d"}.value
 val storage=com.tencent.mm.storage.v4()
 fun blocked(event:Int=3,source:Any=storage,talker:Any?="hidden"):Boolean {
  val p=MethodHookParam(arrayOf(event,source,talker),true)
  row.beforeHookedMethod(p)
  return p.result == null
 }
 check(blocked()){"HIDDEN_UPDATE_NOT_BLOCKED"}
 for(e in listOf(1,2,4,5)) check(!blocked(e)){"OTHER_EVENT_BLOCKED"}
 check(!blocked(source=z74.Other()))
 for(t in listOf(null,12,"","ordinary")) check(!blocked(talker=t))
 val hidden=th3.p("hidden")
 val other=vh3.Unrelated(hidden)
 val normal=vh3.a(th3.p("ordinary"))
 val blank=vh3.a(null)
 val input=listOf(vh3.a(hidden),normal,null,other,blank,hidden)
 fun filter(xs:List<Any?>):Any? {
  val p=MethodHookParam(emptyArray(),xs)
  sns.afterHookedMethod(p)
  return p.result
 }
 check(filter(input)==listOf(normal,null,other,blank)){"TIMELINE_SCOPE"}
 check(input.size==6)
 val visible=listOf(normal,other)
 check(filter(visible)===visible)
 with(SecretFriendState) {
  shown=true; check(!blocked() && filter(input)===input)
  shown=false; enabled=false; check(!blocked() && filter(input)===input)
  enabled=true; surface=false; check(!blocked() && filter(input)===input)
  surface=true; check(blocked() && filter(input)==listOf(normal,null,other,blank))
 }
 check(runCatching { SecretFriendNotify.install(cl,9999,false) }.isFailure)
 for(push in listOf(false,true)) {
  val status=SecretFriendNotify.install(cl,2600,push)
  check(status.contains("normal=true light=true"))
  for(name in listOf("d","g")) {
   val cb=hooks.entries.single { it.key.name==name && it.key.declaringClass.name.startsWith("com.tencent.mm.booter.notification.") }.value
   fun muted(id:String?,body:String):Boolean {
    val args=if(name=="d") arrayOf<Any?>(com.tencent.mm.booter.notification.q(),id,body,1,0,false) else arrayOf<Any?>(1L,id,"hidden",body,"avatar",emptyMap<String,String>(),f64.x3())
    val param=MethodHookParam(args,true)
    cb.beforeHookedMethod(param)
    return param.result == null
   }
   check(muted("hidden","sample"))
   check(!muted("normal","hidden"))
   check(!muted("room@chatroom","hidden"))
   check(!muted(null,"hidden"))
   with(SecretFriendState) {
    shown=true;check(!muted("hidden","sample"));shown=false
    enabled=false;check(!muted("hidden","sample"));enabled=true
    surface=false;check(!muted("hidden","sample"));surface=true
    check(muted("hidden","sample"))
   }
  }
 }
 check(com.aeonlab.toolkit.utils.HLog.entries.none { it.contains("hidden") || it.contains("sample") })
 println("PASS notification routes: main, push, exact identity, bypass, restore, missing routes, log privacy")
 println("PASS: ambiguous candidates rejected, 8.0.49 channels, row scope, timeline scope, temporary show, disable and restore")
}`);
function run(args) {
 const r=spawnSync('java',args,{encoding:'utf8',timeout:60000});
 process.stdout.write(r.stdout||''); process.stderr.write(r.stderr||'');
 if(r.error || r.status!==0) throw r.error||Error('channels exit '+r.status);
}
const jarFile=path.join(dir,'channels.jar');
try {
 run(['-Xmx256m','-cp',compiler.join(path.delimiter),'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler','-no-stdlib','-no-reflect','-classpath',stdlib,'-d',jarFile,...sources]);
 run(['-cp',[jarFile,stdlib].join(path.delimiter),pkg+'.MainKt']);
} finally { fs.rmSync(dir,{recursive:true,force:true}); }
