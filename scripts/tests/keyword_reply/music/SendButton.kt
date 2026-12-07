package com.aeonlab.toolkit.hooks.items.script
object ScriptSendButtonHook {
 var handler: (String) -> Boolean = {false}
 fun registerHandler(id: String, callback: (String) -> Boolean): Any { handler = callback; return Any() }
}
