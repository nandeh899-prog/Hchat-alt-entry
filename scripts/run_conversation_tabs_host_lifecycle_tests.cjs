// Focused JVM checks of verbatim production Host lifecycle methods.
// Does not replace Android/Compose integration or the legacy lifecycle suite.
const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const { spawnSync } = require('node:child_process');
const root = path.resolve(__dirname, '..');
const cache = process.env.KOTLIN_CACHE || path.join(os.homedir(), '.gradle/caches/modules-2/files-2.1');
function jar(group, name, version) {
    const dir = path.join(cache, group, name, version);
    for (const hash of fs.readdirSync(dir)) {
        const file = path.join(dir, hash, `${name}-${version}.jar`);
        if (fs.existsSync(file)) return file;
    }
    throw Error(`Missing dependency: ${dir}`);
}
const stdlib = jar('org.jetbrains.kotlin', 'kotlin-stdlib', '2.4.0');
const compiler = [
    jar('org.jetbrains.kotlin', 'kotlin-compiler-embeddable', '2.4.0'), stdlib,
    jar('org.jetbrains.kotlin', 'kotlin-reflect', '2.3.20'),
    jar('org.jetbrains.kotlin', 'kotlin-script-runtime', '2.4.0'),
    jar('org.jetbrains.kotlinx', 'kotlinx-coroutines-core-jvm', '1.8.0'),
    jar('org.jetbrains', 'annotations', '13.0')
];
const output = fs.mkdtempSync(path.join(os.tmpdir(), 'tabs-host-lifecycle-'));
const source = fs.readFileSync(path.join(root,
    'app/src/main/java/com/aeonlab/toolkit/hooks/items/conversationtabs/ConversationTabsRuntime.kt'), 'utf8');
function method(start, end) {
    const a = source.indexOf(start);
    const b = source.indexOf(end, a + start.length);
    if (a < 0 || b < 0) throw Error('Missing production boundary: ' + start);
    return source.slice(a, b);
}
let methods = [
    method('    private fun ensureHost(', '    private fun attach('),
    method('    private fun liveHosts(', '    /** The controller'),
    method('    private fun setHostEnabled(', '    private fun updateGeometry(')
].join('\n');
const mutation = process.env.TABS_HOST_MUTATION;
const mutations = {
    'stale-root': ['previous.root === root', 'true'],
    'skip-owner-destroy': ['host.composeOwner.destroy()', '// missing owner destroy'],
    'skip-observer-cleanup': [
        'host.layoutListener?.let(observer::removeOnGlobalLayoutListener)',
        '// missing observer cleanup'
    ]
};
if (mutation) {
    const edit = mutations[mutation];
    if (!edit || !methods.includes(edit[0])) throw Error('Missing mutation boundary: ' + mutation);
    methods = methods.replace(edit[0], edit[1]);
}
const fixture = fs.readFileSync(path.join(root,
    'scripts/tests/conversation_tabs_lifecycle/HostLifecycleFixture.kt.in'), 'utf8');
if (!fixture.includes('// PRODUCTION_METHODS')) throw Error('Missing fixture insertion point');
const file = path.join(output, 'HostLifecycle.kt');
fs.writeFileSync(file, fixture.replace('// PRODUCTION_METHODS', methods));
function run(args) {
    const result = spawnSync(process.env.JAVA || 'java', args, {
        cwd: root, encoding: 'utf8', timeout: 120000
    });
    process.stdout.write(result.stdout || '');
    process.stderr.write(result.stderr || '');
    if (result.error || result.status !== 0) {
        throw result.error || Error('Host lifecycle check failed: ' + result.status);
    }
}
const artifact = path.join(output, 'host.jar');
run(['-Xmx256m', '-cp', compiler.join(path.delimiter),
    'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler', '-no-stdlib', '-no-reflect',
    '-classpath', stdlib, '-d', artifact, file]);
run(['-cp', [artifact, stdlib].join(path.delimiter), 'HostLifecycleKt']);
console.log('Test artifacts: ' + output);
