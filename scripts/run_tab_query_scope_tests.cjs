const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const {spawnSync} = require('node:child_process');
const root = path.resolve(__dirname, '..');
const harness = fs.readFileSync(path.join(__dirname, 'run_global_menu_sidebar_tests.cjs'), 'utf8');
eval(harness.slice(harness.indexOf('const cache ='), harness.indexOf('const source =')).replaceAll('const ', 'var '));
const source = fs.readFileSync(path.join(root, 'app/src/main/java/com/aeonlab/toolkit/hooks/items/conversationgroup/ConversationGroupHomeProjection.kt'), 'utf8');
function block(signature) {
  const start = source.indexOf(signature);
  if (start < 0) throw Error('Missing method: ' + signature);
  let end = source.indexOf('{', start) + 1, depth = 1;
  while (depth && end < source.length) {
    const c = source[end++];
    if (c === '{') depth++;
    if (c === '}') depth--;
  }
  if (depth) throw Error('Unbalanced method');
  return source.slice(start, end);
}
let enter = block('    private fun enterQuery(');
let leave = block('    private fun leaveQuery(');
const mark = block('    private fun markQueryFilterApplied(');
if (process.argv.includes('--mutate-inherit')) {
  const old = 'if (scopes.isEmpty()) tabFilter() else scopes.last().filter';
  if (!enter.includes(old)) throw Error('Inheritance mutation missing');
  enter = enter.replace(old, 'tabFilter()');
}
if (process.argv.includes('--mutate-cleanup')) {
  const old = 'if (scopes.isEmpty()) queryScopes.remove()';
  if (!leave.includes(old)) throw Error('Cleanup mutation missing');
  leave = leave.replace(old, '// cleanup removed');
}
const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'tab-query-scope-'));
const fixture = path.join(dir, 'QueryScope.kt');
fs.writeFileSync(fixture, `
data class Installation(val lifecycle: Long, val hooks: Long)
data class Filter(val name: String)
object Subject {
 private data class QueryScope(val installation: Installation, val filter: Filter?, var rootApplied: Boolean = false)
 private val queryScopes = ThreadLocal<ArrayDeque<QueryScope>>()
 private val legacyDepth = ThreadLocal<Int>()
 var selected: Filter? = Filter("PRIVATE")
 fun tabFilter() = selected
 ${enter}
 ${leave}
 ${mark}
 fun test() {
  var checks = 0
  fun expect(value: Boolean, label: String) { checks++; check(value) { "Scope check " + checks + ": " + label } }
  val first = Installation(1, 1)
  val second = Installation(2, 1)
  leaveQuery(first)
  markQueryFilterApplied()
  expect(queryScopes.get() == null, "empty leave and mark are safe")
  enterQuery(first)
  expect(queryScopes.get()!!.size == 1 && queryScopes.get()!!.last().filter?.name == "PRIVATE", "capture outer filter")
  selected = Filter("GROUP")
  enterQuery(first)
  expect(queryScopes.get()!!.last().filter?.name == "PRIVATE", "nested query inherits snapshot")
  markQueryFilterApplied()
  expect(queryScopes.get()!!.last().rootApplied, "mark current scope")
  expect(!queryScopes.get()!!.first().rootApplied, "nested mark does not corrupt outer frame")
  leaveQuery(second)
  expect(queryScopes.get()!!.size == 2, "mismatched leave cannot pop current scope")
  leaveQuery(first)
  expect(queryScopes.get()!!.size == 1 && queryScopes.get()!!.last().filter?.name == "PRIVATE", "restore outer scope")
  markQueryFilterApplied()
  enterQuery(first)
  expect(!queryScopes.get()!!.last().rootApplied, "new nested query owns its application flag")
  leaveQuery(first)
  expect(queryScopes.get()!!.last().rootApplied, "outer application flag survives nested query")
  leaveQuery(first)
  expect(queryScopes.get() == null, "final exit removes thread local")
  enterQuery(first)
  expect(queryScopes.get()!!.last().filter?.name == "GROUP", "new top-level query captures new selection")
  legacyDepth.set(5)
  selected = Filter("OFFICIAL")
  enterQuery(second)
  expect(queryScopes.get()!!.size == 1 && queryScopes.get()!!.last().installation == second, "generation change replaces stale stack")
  expect(legacyDepth.get() == null && queryScopes.get()!!.last().filter?.name == "OFFICIAL", "generation change resets depth and captures selection")
  leaveQuery(first)
  expect(queryScopes.get()!!.size == 1, "old generation leave does not erase replacement")
  var workerClean = false
  val worker = Thread {
   workerClean = queryScopes.get() == null
   enterQuery(second)
   markQueryFilterApplied()
   leaveQuery(second)
   workerClean = workerClean && queryScopes.get() == null
  }
  worker.start(); worker.join()
  expect(workerClean && !queryScopes.get()!!.last().rootApplied, "worker scope is thread isolated")
  leaveQuery(second)
  selected = null
  enterQuery(second)
  expect(queryScopes.get()!!.last().filter == null, " filter is preserved")
  leaveQuery(second)
  expect(queryScopes.get() == null, "-filter query also cleans up")
  println("Tab query scope: " + checks + " production-method checks passed")
 }
}
fun main() = Subject.test()
`);
function run(args) {
  const r = spawnSync('java', args, {cwd: root, encoding: 'utf8', timeout: 60000});
  process.stdout.write(r.stdout || '');
  process.stderr.write(r.stderr || '');
  if (r.error || r.status !== 0) throw r.error || Error('Scope JVM check failed: ' + r.status);
}
const artifactPath = path.join(dir, 'scope.jar');
run(['-Xmx256m', '-cp', compiler.join(path.delimiter), 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler', '-no-stdlib', '-no-reflect', '-classpath', stdlib, '-d', artifactPath, fixture]);
run(['-cp', [artifactPath, stdlib].join(path.delimiter), 'QueryScopeKt']);
