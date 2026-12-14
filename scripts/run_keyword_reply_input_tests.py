#!/usr/bin/env python3
"""Compile real trigger settings and question audio ownership without Gradle."""
import os, subprocess, tempfile
from pathlib import Path
ROOT=Path(__file__).resolve().parents[1]
CACHE=Path('/root/.gradle/caches/modules-2/files-2.1')
def jar(g,n,v): return str(next((CACHE/g/n/v).glob('*/*.jar')))
stdlib=jar('org.jetbrains.kotlin','kotlin-stdlib','2.4.0')
compiler=[jar('org.jetbrains.kotlin','kotlin-compiler-embeddable','2.4.0'),stdlib,jar('org.jetbrains.kotlin','kotlin-reflect','2.3.20'),jar('org.jetbrains.kotlin','kotlin-script-runtime','2.4.0'),jar('org.jetbrains.kotlinx','kotlinx-coroutines-core-jvm','1.8.0'),jar('org.jetbrains','annotations','13.0')]
deps=[stdlib,jar('org.json','json','20240303')]
base=ROOT/'app/src/main/java/com/aeonlab/toolkit/hooks/items'
with tempfile.TemporaryDirectory(prefix='keyword-input-') as temp:
    out=Path(temp)
    (out/'Context.kt').write_text('package android.content; open class Context')
    (out/'Storage.kt').write_text("""package com.aeonlab.toolkit.preferences
import android.content.Context
object AeonLabStorage {
 val prefs=Prefs()
 fun preferences(c:Context,n:String)=prefs
}
class Prefs {
 val values=mutableMapOf<String,String>()
 val all: Map<String,Any> get()=values
 fun getString(k:String,d:String?)=values[k]?:d
 fun getBoolean(k:String,d:Boolean)=values[k]?.toBoolean()?:d
 fun edit()=this
 fun putString(k:String,v:String)=apply { values[k]=v }
 fun commit()=true
}
""")
    sources=[base/'musicorder/MusicSourcePolicy.kt',base/'musicorder/QQMusicOrderSettings.kt',base/'musicorder/QQMusicOrderCommand.kt',base/'autoreply/XiaozhiQuestionAudio.kt',out/'Context.kt',out/'Storage.kt',ROOT/'scripts/tests/keyword_reply/InputRegression.kt']
    cp=':'.join(deps)
    subprocess.run(['java','-Xmx256m','-cp',':'.join(compiler),'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler','-no-stdlib','-no-reflect','-classpath',cp,'-d',str(out/'test.jar'),*map(str,sources)],check=True,timeout=120)
    subprocess.run(['java','-Xmx256m','-cp',str(out/'test.jar')+':'+cp,'com.aeonlab.toolkit.hooks.items.autoreply.InputRegressionKt'],check=True,timeout=30)
# Guard actual production transport and factory wiring, not a reimplementation.
runtime=(base/'autoreply/AutoReplyRuntime.kt').read_text()
method=runtime.split('    private fun sendXiaozhiQuestionInput(',1)[1].split('    private fun synthesizeConfiguredQuestionOpusFrames(',1)[0]
assert 'textOnly' not in method
assert 'if (question.length <= XIAOZHI_WAKE_TEXT_MAX_LENGTH)' in method
assert 'synthesizeConfiguredQuestionOpusFrames(question, questionAudio, active)' in method
assert 'if (!active()) return@schedule' in method and 'inputFailed()' in method
factory=(base/'keywordreply/KeywordReplyBotFactory.kt').read_text()
assert 'questionAudio = { text, active ->' in factory and 'preserveText = true' in factory
print('Production input transport/configuration guards passed')
