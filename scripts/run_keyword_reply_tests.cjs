// Compile production lifecycle/attachment methods against minimal JVM Android/Xposed fixtures.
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
    throw new Error(`Missing dependency: ${dir}`);
}
const stdlib = jar('org.jetbrains.kotlin', 'kotlin-stdlib', '2.4.0');
const json = jar('org.json', 'json', '20240303');
const dependencies = [stdlib,json].join(path.delimiter);
const compiler = [
    jar('org.jetbrains.kotlin', 'kotlin-compiler-embeddable', '2.4.0'), stdlib,
    jar('org.jetbrains.kotlin', 'kotlin-reflect', '2.3.20'),
    jar('org.jetbrains.kotlin', 'kotlin-script-runtime', '2.4.0'),
    jar('org.jetbrains.kotlinx', 'kotlinx-coroutines-core-jvm', '1.8.0'),
    jar('org.jetbrains', 'annotations', '13.0')
];
const output = fs.mkdtempSync(path.join(os.tmpdir(), 'hchat-conversation-tabs-lifecycle-'));
const artifact = path.join(output, 'tabs-lifecycle.jar');

const tests = path.join(root, 'scripts/tests/keyword_reply');
function run(command, args) {
 const result = spawnSync(command, args, {cwd: root, encoding: 'utf8', timeout: 120000});
 process.stdout.write(result.stdout || ''); process.stderr.write(result.stderr || '');
 if(result.error || result.status !== 0) throw result.error || new Error('Check failed: '+result.status);
}
run('java', ['-Xmx256m','-cp', compiler.join(path.delimiter),'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler',
 '-no-stdlib','-no-reflect','-classpath',dependencies,'-d',artifact,
 ...['KeywordReplyLegacyConfig.kt', 'KeywordReplyConfigMigration.kt', 'KeywordReplyAiImport.kt', 'KeywordReplyFeature.kt', 'KeywordReplyNativeSettings.kt', 'KeywordReplyConfigStore.kt', 'KeywordReplyActivation.kt', 'KeywordReplyNativeRuntime.kt', 'KeywordReplyPolicy.kt', 'KeywordReplyRuleEngine.kt', 'KeywordReplyIngress.kt', 'KeywordReplyRuleExecutor.kt', 'KeywordReplySender.kt', 'KeywordReplyMusicPolicy.kt', 'KeywordReplyMedia.kt', 'KeywordReplyBotPolicy.kt', 'KeywordReplyBotDispatcher.kt', 'KeywordReplyVisionPolicy.kt'].map(n=>path.join(root,'app/src/main/java/com/aeonlab/toolkit/hooks/items/keywordreply',n)),
 ...['Android.kt','Storage.kt','Ui.kt','Events.kt','Feature.kt','Log.kt','Regression.kt','NativeFactory.kt'].map(n=>path.join(tests,n)),
 ...['Activity.kt','Changes.kt','Message.kt','RuntimeApis.kt','Scheduled.kt'].map(n=>path.join(tests,'native/runtime',n)),
 path.join(root,'app/src/main/java/com/aeonlab/toolkit/hooks/items/scheduledtask/ScheduledNetworkContent.kt')]);
run('java', ['-cp', artifact+path.delimiter+dependencies,
 'com.aeonlab.toolkit.hooks.items.keywordreply.RegressionKt']);
