#!/usr/bin/env python3
"""Compile production appearance exporter/importer with JVM storage/image adapters; no Gradle."""
import os, re, subprocess, tempfile
from pathlib import Path
ROOT = Path(__file__).resolve().parents[1]
BASE = ROOT/'app/src/main/java/com/aeonlab/toolkit'
LIB = Path('/root/work/kotlinlib')
JSON = next(Path('/root/.gradle/caches/modules-2/files-2.1/org.json/json/20240303').glob('*/*.jar'))
with tempfile.TemporaryDirectory(prefix='appearance-test-') as tmp:
    out = Path(tmp)
    def write(name, text):
        p = out/name
        p.write_text(text)
        return p
    sources = [BASE/'hooks/items/theme/ThemeAppearance.kt']
    sources.append(write('Context.kt', 'package android.content\nclass Context(val dir: java.io.File)'))
    sources.append(write('Base64.kt', '''package android.util
object Base64 {
 const val NO_WRAP=2; const val DEFAULT=0
 fun encodeToString(data: ByteArray, flags: Int) = java.util.Base64.getEncoder().encodeToString(data)
 fun decode(data: String, flags: Int) = java.util.Base64.getDecoder().decode(data)
}'''))
    sources.append(write('BitmapFactory.kt', '''package android.graphics
object BitmapFactory {
 class Options { var inJustDecodeBounds=false; var outWidth=0; var outHeight=0 }
 fun decodeByteArray(data: ByteArray, off: Int, len: Int, options: Options) {
  val image = javax.imageio.ImageIO.read(java.io.ByteArrayInputStream(data))
  options.outWidth=image?.width ?: -1; options.outHeight=image?.height ?: -1
 }
}'''))
    sources.append(write('Storage.kt', '''package com.aeonlab.toolkit.preferences
import android.content.Context
object AeonLabStorage {
 val stores=mutableMapOf<String, Prefs>()
 fun preferences(c: Context, name: String) = stores.getOrPut(name) { Prefs() }
 fun storageDir(c: Context) = c.dir
}
class Prefs {
 val all=linkedMapOf<String, Any>()
 fun edit() = Editor(this)
 fun getBoolean(key: String, default: Boolean) = all[key] as Boolean? ?: default
}
class Editor(val prefs: Prefs) {
 private val changes=linkedMapOf<String, Any?>()
 fun putBoolean(k: String,v: Boolean)=apply { changes[k]=v }
 fun putInt(k: String,v: Int)=apply { changes[k]=v }
 fun putLong(k: String,v: Long)=apply { changes[k]=v }
 fun putFloat(k: String,v: Float)=apply { changes[k]=v }
 fun putString(k: String,v: String)=apply { changes[k]=v }
 fun remove(k: String)=apply { changes[k]=null }
 fun apply() { changes.forEach { (k,v) -> if(v==null) prefs.all.remove(k) else prefs.all[k]=v } }
}'''))
    modules = [('messagebubble','MessageBubble'),('messagetextcolor','MessageTextColor'),('hometextcolor','HomeTextColor'),('chattime','ChatTimeStyle'),('hideavatar','HideChatAvatar'),('roundavatar','RoundAvatar')]
    for pkg, name in modules:
        text=(BASE/f'hooks/items/{pkg}/{name}Settings.kt').read_text()
        constants=re.findall(r'const val (PREFS_NAME|KEY_\w+)\s*=\s*("[^"]*")',text)
        sources.append(write(name+'.kt', f'package com.aeonlab.toolkit.hooks.items.{pkg}\nobject {name}Settings {{\n'+ '\n'.join(f'const val {k}={v}' for k,v in constants)+'\n}'))
    original=(BASE/'hooks/items/messagebubble/MessageBubbleSettings.kt').read_text()
    sources.append(write('Slots.kt', 'package com.aeonlab.toolkit.hooks.items.messagebubble\n'+original[original.index('enum class MessageBubbleSlot'):]))
    sources.append(write('BubbleStore.kt', '''package com.aeonlab.toolkit.hooks.items.messagebubble
object MessageBubbleStore {
 fun remove(c: android.content.Context,s: MessageBubbleSlot): Boolean = java.io.File(java.io.File(c.dir,"message_bubbles"),s.fileName).let { !it.exists() || it.delete() }
}'''))
    sources.append(ROOT/'scripts/tests/theme_appearance/Regression.kt')
    compiler=':'.join(str(p) for p in LIB.glob('*.jar'))
    deps=':'.join([str(LIB/'kotlin-stdlib-2.4.0.jar'),str(JSON)])
    subprocess.run(['java','-Xmx256m','-cp',compiler,'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler','-no-stdlib','-no-reflect','-classpath',deps,'-d',str(out/'tests.jar'),*map(str,sources)],check=True,timeout=90)
    subprocess.run(['java','-cp',str(out/'tests.jar')+':'+deps,'com.aeonlab.toolkit.hooks.items.theme.RegressionKt',tmp],check=True,timeout=30)
