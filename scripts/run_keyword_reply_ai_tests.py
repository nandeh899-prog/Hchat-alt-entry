#!/usr/bin/env python3
"""Exercise production AI service with a loopback HTTP endpoint, without Gradle."""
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
deps = [stdlib, jar('org.json', 'json', '20240303'),
        '/root/work/kotlinlib/okhttp-4.12.0.jar', '/root/work/kotlinlib/okio-jvm-3.6.0.jar']
sources = [ROOT/'scripts/tests/keyword_reply/native/runtime/Scheduled.kt', ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/items/scheduledtask/ScheduledNetworkContent.kt', ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/items/scheduledtask/ScheduledEmojiSource.kt', ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/items/autoreply/AiReplyService.kt',
           ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/items/keywordreply/KeywordReplyPolicy.kt',
           ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/items/keywordreply/KeywordReplyLegacyConfig.kt',
           ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/items/keywordreply/KeywordReplyAiImport.kt',
           ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/items/keywordreply/KeywordReplyBotPolicy.kt',
           ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/items/keywordreply/KeywordReplyBotDispatcher.kt',
           ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/items/keywordreply/KeywordReplyMusicPolicy.kt',
           ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/items/keywordreply/KeywordReplyActivation.kt',
           ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/items/keywordreply/KeywordReplyBotAi.kt',
           ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/items/keywordreply/KeywordReplyEmoji.kt',
           ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/items/keywordreply/KeywordReplyMedia.kt',
           ROOT/'scripts/tests/keyword_reply/Log.kt', *list((ROOT/'scripts/tests/keyword_reply/ai').glob('*.kt'))]
sources += [ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/items/musicorder/MusicSourcePolicy.kt']
env = dict(os.environ, PATH='/usr/bin:/bin', HOME='/root', TMPDIR='/tmp')
with tempfile.TemporaryDirectory(prefix='keyword-ai-') as output:
    artifact = str(Path(output)/'tests.jar')
    subprocess.run(['java', '-Xmx256m', '-cp', ':'.join(compiler), 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler',
                    '-no-stdlib', '-no-reflect', '-classpath', ':'.join(deps), '-d', artifact,
                    *map(str, sources)], cwd=ROOT, env=env, check=True, timeout=120)
    subprocess.run(['java', '-Xmx256m', '-cp', ':'.join([artifact, *deps]),
                    'com.aeonlab.toolkit.hooks.items.autoreply.AiRegressionKt'],
                   cwd=ROOT, env=env, check=True, timeout=60)