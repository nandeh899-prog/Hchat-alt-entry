const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const { spawnSync } = require('node:child_process');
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
    'app/src/main/java/com/aeonlab/toolkit/hooks/items/conversationtabs/ConversationTabsEmptyFooterGuard.kt'), 'utf8');
const start = source.indexOf('    private fun resolveRealCount(');
const end = source.indexOf('    private fun readInt(', start);
if (start < 0 || end < 0) throw new Error('Production method boundary missing');
if ((source.match(/val realCount = resolveRealCount\(list, methods\) \?: return/g) || []).length !== 2)
    throw new Error('Both layout phases must use the safe counter');
const output = fs.mkdtempSync(path.join(os.tmpdir(), 'aeonlab-footer-count-'));
const fixture = path.join(output, 'FooterCount.kt');
fs.writeFileSync(fixture, `
import java.lang.reflect.Method
open class ViewGroup(var nativeValue: Int? = null, var fail: Boolean = false) {
    fun nativeCount(): Int? { check(!fail); return nativeValue }
}
class ListView(var count: Int, var headerViewsCount: Int, var footerViewsCount: Int): ViewGroup()
data class ClassMethods(val getRealCount: Method?)
object KavaReflector { fun invoke(method: Method, target: Any): Any? = method.invoke(target) }
${source.slice(start, end)}
fun main() {
    val absent = ClassMethods(null)
    val present = ClassMethods(ViewGroup::class.java.getMethod("nativeCount"))
    var checks = 0
    fun expect(actual: Int?, expected: Int?) { checks++; check(actual == expected) { "$actual != $expected" } }
    val list = ListView(15, 2, 1)
    list.nativeValue = 7
    expect(resolveRealCount(list, present), 7)
    list.nativeValue = 0
    expect(resolveRealCount(list, present), 0)
    expect(resolveRealCount(list, absent), 12)
    list.fail = true
    expect(resolveRealCount(list, present), 12)
    list.fail = false; list.nativeValue = -1
    expect(resolveRealCount(list, present), 12)
    list.nativeValue = null
    expect(resolveRealCount(list, present), 12)
    expect(resolveRealCount(ListView(0, 2, 1), absent), 0)
    expect(resolveRealCount(ViewGroup(), absent), null)
    expect(resolveRealCount(ViewGroup(null, true), present), null)
    println("Footer count: $checks production-method checks passed")
}
`);
function run(args) {
    const result = spawnSync(process.env.JAVA || 'java', args, {cwd: root, encoding: 'utf8', timeout: 60000});
    process.stdout.write(result.stdout || '');
    process.stderr.write(result.stderr || '');
    if (result.error || result.status !== 0) throw result.error || new Error(`JVM check failed: ${result.status}`);
}
const artifact = path.join(output, 'footer.jar');
run(['-Xmx256m', '-cp', compiler.join(path.delimiter), 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler',
    '-no-stdlib', '-no-reflect', '-classpath', stdlib, '-d', artifact, fixture]);
run(['-cp', [artifact, stdlib].join(path.delimiter), 'FooterCountKt']);
