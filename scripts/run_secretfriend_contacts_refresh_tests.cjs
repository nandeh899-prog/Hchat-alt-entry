const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const {spawnSync} = require('node:child_process');
const root = path.resolve(__dirname, '..');
const harness = fs.readFileSync(path.join(__dirname, 'run_global_menu_sidebar_tests.cjs'), 'utf8');
eval(harness.slice(harness.indexOf('const cache ='), harness.indexOf('const source =')).replaceAll('const ', 'var '));
const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'sf-contacts-'));
const sources = [];
function put(name, content) {const p = path.join(dir, name); fs.writeFileSync(p, content); sources.push(p);}
put('Android.kt', `package android.os
class Looper { companion object { fun getMainLooper() = Looper() } }
class Handler(looper: Looper) {
 companion object {
  private val tasks = java.util.ArrayDeque<Runnable>()
  fun drain() {
   var count = 0
   while (tasks.isNotEmpty()) {
    check(++count < 100) { "Unbounded refresh queue" }
    tasks.removeFirst().run()
   }
  }
 }
 fun post(task: Runnable): Boolean { tasks.addLast(task); return true }
}
`);
put('Hook.kt', `package com.aeonlab.toolkit.xposed.compat
open class XC_MethodHook {
 class MethodHookParam(var thisObject: Any?, var result: Any?)
 open fun afterHookedMethod(param: MethodHookParam) {}
}
`);
put('Reflect.kt', `package com.aeonlab.toolkit.utils
object KavaReflector {
 fun invoke(method: java.lang.reflect.Method, receiver: Any, vararg args: Any?): Any? = method.invoke(receiver, *args)
}
`);
put('Contact.kt', `package com.tencent.mm.storage
// 8.0.49 contains all three names; only k4 belongs to kd4.g.
class a4
class y3
class k4(@JvmField var field_username: String)
`);
const shape = process.argv.includes('--ambiguous') ? 'ambiguous' :
 process.argv.includes('--missing') ? 'missing' : 'normal';
put('Row.kt', `package kd4
class g(@JvmField val d: ${shape === 'missing' ? 'Any' : 'com.tencent.mm.storage.k4'}${shape === 'ambiguous' ? ', @JvmField val duplicate: com.tencent.mm.storage.k4 = d' : ''})
`);
put('OtherRow.kt', `package st5
class g(@JvmField val d: com.tencent.mm.storage.k4)
`);
put('Mvvm.kt', `package com.tencent.mm.plugin.mvvmlist
open class MvvmList {
 var refreshes = 0
 var attempts = 0
 var loading = false
 var onRefresh: (() -> Unit)? = null
 fun o() { attempts++; if (loading) return; refreshes++; onRefresh?.invoke() }
}
`);
put('Live.kt', `package com.tencent.mm.ui.contact.address
class AddressLiveList: com.tencent.mm.plugin.mvvmlist.MvvmList() {
 fun d(input: List<Any?>): List<Any?> = ArrayList(input)
}
`);
put('State.kt', `package com.aeonlab.toolkit.hooks.items.secretfriend
import com.aeonlab.toolkit.xposed.compat.XC_MethodHook
object SecretFriendState {
 enum class Surface { CONTACTS }
 var hiding = true
 var surface = true
 fun active() = hiding
 fun surfaceOn(value: Surface) = surface
 fun hidden() = setOf("hidden")
}
object SecretFriendLog {
 fun i(text: String) {}
 fun w(text: String) {}
 fun e(text: String, error: Throwable) { throw error }
}
object SecretFriendHooks {
 var modern = false
 lateinit var callback: XC_MethodHook
 fun hasCallback() = ::callback.isInitialized
 fun loadClass(cl: ClassLoader, vararg names: String): Class<*>? {
  for (name in names) {
   if (name == "st5.g" && !modern) continue
   try { return Class.forName(name, true, cl) } catch (_: ClassNotFoundException) {}
  }
  return null
 }
 fun hook(method: java.lang.reflect.Method?, hook: XC_MethodHook): Boolean {
  callback = hook
  return method != null
 }
}
`);
put('Main.kt', `package com.aeonlab.toolkit.hooks.items.secretfriend
import com.aeonlab.toolkit.xposed.compat.XC_MethodHook
import com.tencent.mm.ui.contact.address.AddressLiveList
import com.tencent.mm.storage.k4
fun main(args: Array<String>) {
 fun refresh() { SecretFriendContacts.refresh(); android.os.Handler.drain() }
 val modern = args.firstOrNull() == "unknown"
 SecretFriendHooks.modern = modern
 if ("${shape}" != "normal" && !modern) {
  val failure = runCatching {
   SecretFriendContacts.install(AddressLiveList::class.java.classLoader)
  }.exceptionOrNull()
  check(failure is IllegalStateException && failure.message?.contains("联系人字段匹配不唯一或未找到") == true) {
   "Invalid contact shape did not fail at model selection: " + failure
  }
  check(!SecretFriendHooks.hasCallback()) { "Invalid model installed a hook" }
  refresh()
  println("Contacts: ${shape} model rejected before hook installation")
  return
 }
 SecretFriendContacts.install(AddressLiveList::class.java.classLoader)
 val live = AddressLiveList()
 val raw: List<Any?> = if (modern) listOf(st5.g(k4("alice")), st5.g(k4("hidden"))) else listOf(kd4.g(k4("alice")), kd4.g(k4("hidden")))
 var visible: List<*> = emptyList<Any>()
 fun emit() {
  val p = XC_MethodHook.MethodHookParam(live, live.d(raw))
  SecretFriendHooks.callback.afterHookedMethod(p)
  visible = p.result as List<*>
 }
 live.onRefresh = { emit() }
 refresh()
 check(live.refreshes == 0) { "Unobserved list must not be refreshed" }
 emit()
 check(visible.size == 1)
 check(raw.size == 2) { "Input snapshot mutated" }
 if (args.firstOrNull() == "busy") {
  live.loading = true
  SecretFriendState.hiding = false
  refresh()
  check(live.attempts == 1 && live.refreshes == 0 && visible.size == 1) { "Busy request was not skipped" }
  // Model the verified ordering: loading=false, then projection uses current policy.
  live.loading = false
  emit()
  check(visible.size == 2) { "Load completion did not restore shown contact" }
  live.loading = true
  SecretFriendState.hiding = true
  refresh()
  check(live.attempts == 2 && live.refreshes == 0)
  live.loading = false
  emit()
  check(visible.size == 1) { "Load completion did not hide contact" }
  SecretFriendState.hiding = false
  SecretFriendContacts.refresh()
  check(visible.size == 1) { "Handler must not execute synchronously" }
  android.os.Handler.drain()
  check(live.refreshes == 1 && visible.size == 2)
  check(raw.size == 2)
  println("Contacts: queued refresh and busy-load completion hide/show checks passed")
  return
 }
 SecretFriendState.hiding = false
 refresh()
 if (modern) {
  check(live.refreshes == 0) { "Unverified version invoked obfuscated refresh" }
  emit(); check(visible.size == 2)
  println("Contacts: unknown-version guard passed")
  return
 }
 check(live.refreshes == 1 && visible.size == 2) { "Shown contact not restored through reload" }
 SecretFriendState.hiding = true
 refresh()
 check(live.refreshes == 2 && visible.size == 1)
 refresh()
 check(live.refreshes == 3 && visible.size == 1)
 SecretFriendState.surface = false
 refresh()
 check(visible.size == 2)
 check(raw.size == 2)
 println("Contacts: hide/show/reload/repeat/surface/input-preservation checks passed")
}
`);
sources.push(path.join(root, 'app/src/main/java/com/aeonlab/toolkit/hooks/items/secretfriend/SecretFriendContacts.kt'));
sources.push(path.join(root, 'app/src/main/java/com/aeonlab/toolkit/hooks/items/secretfriend/SecretFriendHostNames.kt'));
function run(args) {
 const r = spawnSync('java', args, {cwd:root, encoding:'utf8', timeout:60000, stdin:'ignore'});
 process.stdout.write(r.stdout || ''); process.stderr.write(r.stderr || '');
 if(r.error || r.status !== 0) throw r.error || Error('Contacts test failed: '+r.status);
}
const artifact = path.join(dir,'contacts.jar');
run(['-Xmx256m','-cp',compiler.join(path.delimiter),'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler','-no-stdlib','-no-reflect','-classpath',stdlib,'-d',artifact,...sources]);
run(['-cp',[artifact,stdlib].join(path.delimiter),'com.aeonlab.toolkit.hooks.items.secretfriend.MainKt']);
run(['-cp',[artifact,stdlib].join(path.delimiter),'com.aeonlab.toolkit.hooks.items.secretfriend.MainKt','unknown']);

run(['-cp',[artifact,stdlib].join(path.delimiter),'com.aeonlab.toolkit.hooks.items.secretfriend.MainKt','busy']);
if (shape === 'normal') {
 for (const flag of ['--ambiguous', '--missing']) {
  const result = spawnSync(process.execPath, [__filename, flag], {
   cwd: root, encoding: 'utf8', timeout: 180000, stdio: ['ignore', 'pipe', 'pipe']
  });
  process.stdout.write(result.stdout || '');
  process.stderr.write(result.stderr || '');
  if (result.error || result.status !== 0) {
   throw result.error || Error('Contacts boundary failed: ' + flag + ' / ' + result.status);
  }
 }
}
