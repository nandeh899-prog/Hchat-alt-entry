#!/usr/bin/env python3
"""Compile actual LVBuffer decoder and @ model without Gradle."""
import os, subprocess, tempfile
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
CACHE=Path('/root/.gradle/caches/modules-2/files-2.1')
def jar(g,n,v): return str(next((CACHE/g/n/v).glob('*/*.jar')))
stdlib=jar('org.jetbrains.kotlin','kotlin-stdlib','2.4.0')
compiler=[jar('org.jetbrains.kotlin','kotlin-compiler-embeddable','2.4.0'),stdlib,
 jar('org.jetbrains.kotlin','kotlin-reflect','2.3.20'),jar('org.jetbrains.kotlin','kotlin-script-runtime','2.4.0'),
 jar('org.jetbrains.kotlinx','kotlinx-coroutines-core-jvm','1.8.0'),jar('org.jetbrains','annotations','13.0')]
env=dict(os.environ,PATH='/usr/bin:/bin',HOME='/root',TMPDIR='/tmp')
base=ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/api'
with tempfile.TemporaryDirectory(prefix='message-source-') as output:
 model=str(Path(output)/'model.jar')
 subprocess.run(['java','-Xmx256m','-cp',':'.join(compiler),'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler',
 '-no-stdlib','-no-reflect','-classpath',stdlib,'-d',model,
 *[str(base/'model'/name) for name in ('WeChatMessage.kt','WeChatMessageTypes.kt')]],check=True,env=env,timeout=120)
 cp=':'.join([output,model,stdlib])
 subprocess.run(['javac','-cp',cp,'-d',output,str(base/'message/WeChatMessageSource.java'),
 str(ROOT/'scripts/tests/message_source/MessageSourceRegression.java')],check=True,env=env,timeout=60)
 subprocess.run(['java','-cp',cp,'com.aeonlab.toolkit.hooks.api.message.MessageSourceRegression'],check=True,env=env,timeout=30)
