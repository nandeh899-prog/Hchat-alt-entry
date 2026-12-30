const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const {spawnSync} = require('node:child_process');
const root = path.resolve(__dirname, '..');
const harness = fs.readFileSync(path.join(__dirname, 'run_global_menu_sidebar_tests.cjs'), 'utf8');
eval(harness.slice(harness.indexOf('const cache ='), harness.indexOf('const source =')).replaceAll('const ', 'var '));
const source = fs.readFileSync(path.join(root, 'app/src/main/java/com/aeonlab/toolkit/hooks/items/secretfriend/SecretFriendGesture.kt'), 'utf8');
let names = source.match(/private val TITLE_METHODS = [^\n]+/)[0];
const begin = source.indexOf('        val method = homeUi?.let');
const end = source.indexOf('        if (method == null)', begin);
if (begin < 0 || end < 0) throw Error('Production selection boundary missing');
let selection = source.slice(begin, end);
if (process.argv.includes('--mutate-old')) names = names.replace('"A", "w"', '"A"');
if (process.argv.includes('--mutate-return')) selection = selection.replace('?.takeIf { it.returnType == Void.TYPE }', '');
if (!source.includes('val fallback = installTitleTouchFallback()')) throw Error('Touch fallback removed');
if (!source.includes('HomeUI#${method.name}')) throw Error('Selected anchor absent from diagnostics');
const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'secretfriend-anchor-'));
const fixture = path.join(dir, 'Anchor.kt');
fs.writeFileSync(fixture, `
import java.lang.reflect.Method
object KavaReflector {
 fun findMethodRecursive(owner: Class<*>, name: String, parameter: Class<*>): Method? {
  var current: Class<*>? = owner
  while (current != null) {
   try { return current.getDeclaredMethod(name, parameter) } catch (_: NoSuchMethodException) {}
   current = current.superclass
  }
  return null
 }
}
${names}
fun choose(homeUi: Class<*>?): Method? {
${selection}
 return method
}
open class Old { fun w(value: Boolean) {} }
class New { fun A(value: Boolean) {} }
class Both { fun A(value: Boolean) {}; fun w(value: Boolean) {} }
class WrongReturn { fun A(value: Boolean): Boolean = value; fun w(value: Boolean) {} }
class WrongParameter { fun A(value: Int) {}; fun w(value: Boolean) {} }
class Missing { fun unrelated(value: Boolean) {} }
class Inherited: Old()
fun main() {
 var checks = 0
 fun expect(owner: Class<*>?, expected: String?) {
  checks++
  check(choose(owner)?.name == expected) { "Anchor check $checks failed" }
 }
 expect(Old::class.java, "w")
 expect(New::class.java, "A")
 expect(Both::class.java, "A")
 expect(WrongReturn::class.java, "w")
 expect(WrongParameter::class.java, "w")
 expect(Missing::class.java, null)
 expect(null, null)
 expect(Inherited::class.java, "w")
 println("Secret friend title anchor: $checks production-selection checks passed")
}
`);
function run(args) {
 const r = spawnSync('java', args, {cwd: root, encoding: 'utf8', timeout: 60000, stdin: 'ignore'});
 process.stdout.write(r.stdout || '');
 process.stderr.write(r.stderr || '');
 if (r.error || r.status !== 0) throw r.error || Error('Anchor JVM check failed: ' + r.status);
}
const artifact = path.join(dir, 'anchor.jar');
run(['-Xmx256m', '-cp', compiler.join(path.delimiter), 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler', '-no-stdlib', '-no-reflect', '-classpath', stdlib, '-d', artifact, fixture]);
run(['-cp', [artifact, stdlib].join(path.delimiter), 'AnchorKt']);
