// Compile the production layout observer against a small Android view model.
// Uses the Kotlin compiler directly; does not invoke Gradle or build an APK.
const fs = require('node:fs');
const path = require('node:path');
const os = require('node:os');
const { spawnSync } = require('node:child_process');
const lib = process.argv[2] || process.env.KOTLIN_LIB_DIR;
if (!lib) throw new Error('Pass the directory containing Kotlin compiler, stdlib and dependency JARs.');
const jars = fs.readdirSync(lib).filter(name => /^(kotlin-compiler-embeddable-|kotlin-stdlib-|kotlin-reflect-|kotlin-script-runtime-|kotlinx-coroutines-core-jvm-|annotations-|trove4j-).*\.jar$/.test(name));
const stdlib = jars.find(name => /^kotlin-stdlib-[0-9]/.test(name));
if (!stdlib || !jars.some(name => name.startsWith('kotlin-compiler-embeddable-'))) throw new Error('Missing Kotlin compiler or stdlib');
const java = process.env.JAVA || 'java';
const root = path.resolve(__dirname, '..');
const output = fs.mkdtempSync(path.join(os.tmpdir(), 'hchat-message-details-layout-tests-'));
const jar = path.join(output, 'layout.jar');
function run(args) {
    const result = spawnSync(java, args, { cwd: root, encoding: 'utf8', timeout: 60_000 });
    if (result.stdout) process.stdout.write(result.stdout);
    if (result.stderr) process.stderr.write(result.stderr);
    if (result.error || result.status !== 0) throw result.error || new Error('JVM check failed: ' + result.status);
}
const production = 'app/src/main/java/com/aeonlab/toolkit/hooks/items/aeonlabextra/MessageDetailsLayoutObserver.kt';
let observerSource = production;
const mutations = [
    ['--mutate-host-feedback', 'hostGeometry(currentRoot, it)', 'geometry(currentRoot, currentLabel)'],
    ['--mutate-host-rebind', 'existing.anchor?.get() === anchor', 'true']
];
for (const [flag, before, after] of mutations) {
    if (!process.argv.includes(flag)) continue;
    let source = fs.readFileSync(path.join(root, production), 'utf8');
    if (!source.includes(before)) throw new Error('Missing mutation boundary: ' + flag);
    source = source.replace(before, after);
    observerSource = path.join(output, 'MessageDetailsLayoutObserver.kt');
    fs.writeFileSync(observerSource, source);
}
run(['-Xmx256m', '-cp', jars.map(name => path.join(lib, name)).join(path.delimiter),
    'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler', '-no-stdlib', '-no-reflect',
    '-classpath', path.join(lib, stdlib), '-d', jar,
    observerSource,
    'scripts/tests/message_details_layout/AndroidStub.kt',
    'scripts/tests/message_details_layout/TextViewStub.kt',
    'scripts/tests/message_details_layout/LayoutRegression.kt']);
run(['-cp', jar + path.delimiter + path.join(lib, stdlib), 'com.aeonlab.toolkit.hooks.items.aeonlabextra.LayoutRegressionKt']);
console.log('Test artifacts: ' + output);
