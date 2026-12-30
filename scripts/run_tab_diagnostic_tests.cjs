const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const {spawnSync} = require('node:child_process');
const root = path.resolve(__dirname, '..');
const cache = path.join(os.homedir(), '.gradle/caches/modules-2/files-2.1');
function jar(group, name, version) {
  const dir = path.join(cache, group, name, version);
  for (const hash of fs.readdirSync(dir)) {
    const file = path.join(dir, hash, `${name}-${version}.jar`);
    if (fs.existsSync(file)) return file;
  }
  throw new Error(`Missing dependency: ${dir}`);
}
const stdlib = jar('org.jetbrains.kotlin', 'kotlin-stdlib', '2.4.0');
const compiler = [
  jar('org.jetbrains.kotlin', 'kotlin-compiler-embeddable', '2.4.0'), stdlib,
  jar('org.jetbrains.kotlin', 'kotlin-reflect', '2.3.20'),
  jar('org.jetbrains.kotlinx', 'kotlinx-coroutines-core-jvm', '1.8.0'),
  jar('org.jetbrains', 'annotations', '13.0')
];
const source = fs.readFileSync(path.join(root,
  'app/src/main/java/com/aeonlab/toolkit/hooks/items/conversationgroup/ConversationGroupHomeProjection.kt'), 'utf8');
const start = source.indexOf('    private val diagnosticLock');
const end = source.indexOf('    fun setTabFilter', start);
if (start < 0 || end < 0) throw new Error('Production diagnostic boundary missing');
let methods = source.slice(start, end).replaceAll('android.os.SystemClock', 'Clock');
if (process.argv.includes('--mutate')) methods = methods.replace('diagnosticBudget--', '// removed budget decrement');
const countStart = source.indexOf('                        val count = if (param.hasThrowable())');
const countEnd = source.indexOf('                        writeTabDiagnostic(', countStart);
if (countStart < 0 || countEnd < 0) throw new Error('Production cursor diagnostic boundary missing');
let countBranch = source.slice(countStart, countEnd);
if (process.argv.includes('--mutate-cursor')) {
  if (!countBranch.includes('is Array<*>')) throw new Error('Cursor mutation did not match');
  countBranch = countBranch.replace('is Array<*>', 'is Cursor -> result.count\n                            is Array<*>');
}
methods += `
    interface Cursor { val count: Int }
    class NativeCursorModel(val rows: Int): Cursor {
        var enabled = false
        var cachedCount = -1
        var cacheReady = false
        var reads = 0
        override val count: Int get() {
            reads++
            if (cachedCount == -1) {
                if (enabled) cacheReady = true
                cachedCount = rows
            }
            return cachedCount
        }
    }
    class Param(val failed: Boolean) { fun hasThrowable() = failed }
    fun observedCount(result: Any?, failed: Boolean = false): Int {
        val param = Param(failed)
${countBranch}
        return count
    }
    fun verifyCursorDiagnostics() {
        for (rows in listOf(0, 31)) {
            val cursor = NativeCursorModel(rows)
            check(observedCount(cursor) == -1) { "Diagnostic must not read native Cursor" }
            check(cursor.reads == 0 && cursor.cachedCount == -1 && !cursor.cacheReady)
            cursor.enabled = true
            check(cursor.count == rows && cursor.cacheReady)
            val oldOrder = NativeCursorModel(rows)
            oldOrder.count
            oldOrder.enabled = true
            oldOrder.count
            check(!oldOrder.cacheReady) { "Model must reproduce premature-count hazard" }
        }
        check(observedCount(arrayOf(1, 2)) == 2)
        check(observedCount(null) == -1)
        val failed = NativeCursorModel(0)
        check(observedCount(failed, true) == -2 && failed.reads == 0)
        println("Cursor diagnostic initialization: 11 model/production-branch checks passed")
    }
    init { verifyCursorDiagnostics() }
`;
const output = fs.mkdtempSync(path.join(os.tmpdir(), 'tab-diagnostic-'));
const fixture = path.join(output, 'Diagnostic.kt');
fs.writeFileSync(fixture, `
object Clock { @Volatile var now = 100L; fun uptimeMillis() = now }
object HLog {
    val lines = mutableListOf<String>()
    var fail = false
    fun i(line: String) { if (fail) error("logger failure"); lines.add(line) }
}
enum class Kind { PRIVATE }
class Tab { val kind = Kind.PRIVATE }
class Filter { val tab = Tab() }
object Production {
    const val TAG = "[test]"
    fun tabFilter(): Filter? = Filter()
${methods}
    fun test() {
        var checks = 0
        fun expect(value: Boolean) { checks++; check(value) { "Diagnostic check $checks failed" } }
        expect(!takeDiagnosticSlot())
        beginTabDiagnostics()
        expect(HLog.lines.size == 1)
        repeat(23) { expect(takeDiagnosticSlot()) }
        expect(!takeDiagnosticSlot())
        beginTabDiagnostics()
        Clock.now += 8001
        expect(!takeDiagnosticSlot())
        beginTabDiagnostics()
        Clock.now += 8000
        expect(takeDiagnosticSlot())
        Clock.now++
        expect(!takeDiagnosticSlot())
        beginTabDiagnostics()
        val accepted = java.util.concurrent.atomic.AtomicInteger()
        val latch = java.util.concurrent.CountDownLatch(1)
        val workers = List(48) { Thread {
            latch.await()
            if (takeDiagnosticSlot()) accepted.incrementAndGet()
        }.also { it.start() } }
        latch.countDown(); workers.forEach { it.join() }
        expect(accepted.get() == 23)
        expect(!takeDiagnosticSlot())
        beginTabDiagnostics()
        HLog.fail = true
        traceTabQuery("logger-error")
        HLog.fail = false
        expect(takeDiagnosticSlot())
        expect(HLog.lines.all { it == "[test] tab-diagnostic stage=selected kind=PRIVATE rows=-1 flags=0" })
        println("Tab diagnostics: $checks production-method checks passed")
    }
}
fun main() = Production.test()
`);
function run(args) {
  const result = spawnSync(process.env.JAVA || 'java', args,
    {cwd: root, encoding: 'utf8', timeout: 60000});
  process.stdout.write(result.stdout || '');
  process.stderr.write(result.stderr || '');
  if (result.error || result.status !== 0) throw result.error || new Error(`JVM check failed: ${result.status}`);
}
const artifact = path.join(output, 'diagnostic.jar');
run(['-Xmx256m', '-cp', compiler.join(path.delimiter), 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler',
  '-no-stdlib', '-no-reflect', '-classpath', stdlib, '-d', artifact, fixture]);
run(['-cp', [artifact, stdlib].join(path.delimiter), 'DiagnosticKt']);
