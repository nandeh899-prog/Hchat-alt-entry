package com.aeonlab.toolkit.utils
object HLog {
    val messages = ArrayList<String>()
    fun i(message: String) { messages.add(message) }
    fun e(message: String) { messages.add(message) }
    fun e(message: String, error: Throwable) { messages.add(message) }
}
