#!/usr/bin/env python3
"""Compile and run native keyword migration/policy against real org.json, without Gradle."""
import os
import subprocess
import tempfile
from pathlib import Path
ROOT = Path(__file__).resolve().parents[1]
CACHE = Path('/root/.gradle/caches/modules-2/files-2.1')
def jar(group, name, version):
    return str(next((CACHE/group/name/version).glob('*/*.jar')))
stdlib = jar('org.jetbrains.kotlin', 'kotlin-stdlib', '2.4.0')
compiler = [jar('org.jetbrains.kotlin', 'kotlin-compiler-embeddable', '2.4.0'), stdlib,
            jar('org.jetbrains.kotlin', 'kotlin-reflect', '2.3.20'),
            jar('org.jetbrains.kotlin', 'kotlin-script-runtime', '2.4.0'),
            jar('org.jetbrains.kotlinx', 'kotlinx-coroutines-core-jvm', '1.8.0'),
            jar('org.jetbrains', 'annotations', '13.0')]
json_jar = jar('org.json', 'json', '20240303')
base = ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/items/keywordreply'
sources = [base/name for name in ['KeywordReplyLegacyConfig.kt', 'KeywordReplyConfigMigration.kt', 'KeywordReplyPolicy.kt', 'KeywordReplyRuleEngine.kt', 'KeywordReplyAiImport.kt', 'KeywordReplyIngress.kt', 'KeywordReplyRuleExecutor.kt', 'KeywordReplySender.kt', 'KeywordReplyNativeRuntime.kt', 'KeywordReplyMusicPolicy.kt', 'KeywordReplyMedia.kt', 'KeywordReplyBotPolicy.kt', 'KeywordReplyActivation.kt', 'KeywordReplyBotDispatcher.kt', 'KeywordReplyConfigStore.kt', 'KeywordReplySettingsModel.kt', 'KeywordReplyRuleTransfer.kt', 'KeywordReplyBotReply.kt', 'KeywordReplyNativeSettings.kt', 'KeywordReplyTtsPolicy.kt', 'KeywordReplyVisionPolicy.kt', 'KeywordReplyEmoji.kt']]
sources += [base.parent/'textvoice/TextVoiceCloudPolicy.kt']
sources += list((ROOT/'scripts/tests/keyword_reply/native').glob('*.kt'))
sources += list((ROOT/'scripts/tests/keyword_reply/native/runtime').glob('*.kt'))
sources += [ROOT/'scripts/tests/keyword_reply/Log.kt', ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/items/scheduledtask/ScheduledNetworkContent.kt', ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/items/scheduledtask/ScheduledEmojiSource.kt']
sources += [ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/items/musicorder/MusicSourcePolicy.kt']
env = dict(os.environ, PATH='/usr/bin:/bin', HOME='/root', TMPDIR='/tmp')
with tempfile.TemporaryDirectory(prefix='keyword-native-') as output:
    artifact = str(Path(output)/'tests.jar')
    subprocess.run(['java', '-Xmx256m', '-cp', ':'.join(compiler), 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler',
                    '-no-stdlib', '-no-reflect', '-classpath', stdlib+':'+json_jar, '-d', artifact,
                    *map(str, sources)], cwd=ROOT, env=env, check=True, timeout=120)
    subprocess.run(['java', '-Xmx256m', '-cp', ':'.join([artifact, stdlib, json_jar]),
                    'com.aeonlab.toolkit.hooks.items.keywordreply.NativeRegressionKt'],
                   cwd=ROOT, env=env, check=True, timeout=60)
