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
class Handler(looper: Looper) { fun post(task: Runnable): Boolean { task.run(); return true } }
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
class k4(@JvmField var field_username: String)
`);
put('Row.kt', `package kd4
class g(@JvmField val d: com.tencent.mm.storage.k4)
`);
put('OtherRow.kt', `package st5
class g(@JvmField val d: com.tencent.mm.storage.k4)
`);
put('Mvvm.kt', `package com.tencent.mm.plugin.mvvmlist
open class MvvmList {
 var refreshes = 0
 var onRefresh: (() -> Unit)? = null
 fun o() { refreshes++; onRefresh?.invoke() }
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
 val modern = args.firstOrNull() == "unknown"
 SecretFriendHooks.modern = modern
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
 SecretFriendContacts.refresh()
 check(live.refreshes == 0) { "Unobserved list must not be refreshed" }
 emit()
 check(visible.size == 1)
 check(raw.size == 2) { "Input snapshot mutated" }
 SecretFriendState.hiding = false
 SecretFriendContacts.refresh()
 if (modern) {
  check(live.refreshes == 0) { "Unverified version invoked obfuscated refresh" }
  emit(); check(visible.size == 2)
  println("Contacts: unknown-version guard passed")
  return
 }
 check(live.refreshes == 1 && visible.size == 2) { "Shown contact not restored through reload" }
 SecretFriendState.hiding = true
 SecretFriendContacts.refresh()
 check(live.refreshes == 2 && visible.size == 1)
 SecretFriendContacts.refresh()
 check(live.refreshes == 3 && visible.size == 1)
 SecretFriendState.surface = false
 SecretFriendContacts.refresh()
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
