#!/usr/bin/env python3
"""Exercise production music service with a loopback HTTP endpoint, without Gradle."""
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
sources = [ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/items/musicorder/MusicSourcePolicy.kt', ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/items/musicorder/MusicApiDiscovery.kt', ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/items/musicorder/QQMusicOrderCommand.kt', ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/items/musicorder/NativeMusicTool.kt',
           ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/items/musicorder/NativeMusicProvider.kt',
           ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/items/musicorder/MusicService.kt',
           ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/items/musicorder/QQMusicOrderRuntime.kt',
           ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/items/keywordreply/KeywordReplyPolicy.kt',
           ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/items/keywordreply/KeywordReplyMusicPolicy.kt',
           ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/items/keywordreply/KeywordReplyMusic.kt',
           ROOT/'scripts/tests/keyword_reply/Log.kt', *list((ROOT/'scripts/tests/keyword_reply/music').glob('*.kt'))]
env = dict(os.environ, PATH='/usr/bin:/bin', HOME='/root', TMPDIR='/tmp')
with tempfile.TemporaryDirectory(prefix='keyword-music-') as output:
    artifact = str(Path(output)/'tests.jar')
    subprocess.run(['java', '-Xmx256m', '-cp', ':'.join(compiler), 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler',
                    '-no-stdlib', '-no-reflect', '-classpath', ':'.join(deps), '-d', artifact,
                    *map(str, sources)], cwd=ROOT, env=env, check=True, timeout=120)
    subprocess.run(['java', '-Xmx256m', '-cp', ':'.join([artifact, *deps]),
                    'com.aeonlab.toolkit.hooks.items.musicorder.MusicRegressionKt'],
                   cwd=ROOT, env=env, check=True, timeout=60)
with tempfile.TemporaryDirectory(prefix='music-uin-') as output:
    harness = Path(output)/'UinRegression.kt'
    harness.write_text('package com.aeonlab.toolkit.hooks.items.musicorder\nfun main() {\n    var value = "123456789"\n    val client = QQMusicClient { value }\n    val method = client.javaClass.getDeclaredMethod("liteComm").apply { isAccessible = true }\n    fun uid() = (method.invoke(client) as org.json.JSONObject).getString("uid")\n    check(uid() == "123456789")\n    value = "987654321"; check(uid() == "987654321")\n    value = ""; check(uid() == "3449496653")\n    value = "bad"; check(uid() == "3449496653")\n    println("Production QQMusicClient: 4 UIN assertions passed")\n}\n')
    artifact = str(Path(output)/'uin.jar')
    subprocess.run(['java', '-Xmx256m', '-cp', ':'.join(compiler), 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler',
                    '-no-stdlib', '-no-reflect', '-classpath', ':'.join(deps), '-d', artifact,
                    str(ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/items/musicorder/QQMusicClient.kt'),
                    str(ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/items/musicorder/MusicSourcePolicy.kt'), str(harness)],
                   cwd=ROOT, env=env, check=True, timeout=120)
    subprocess.run(['java', '-Xmx256m', '-cp', ':'.join([artifact, *deps]),
                    'com.aeonlab.toolkit.hooks.items.musicorder.UinRegressionKt'], cwd=ROOT, env=env, check=True, timeout=30)
