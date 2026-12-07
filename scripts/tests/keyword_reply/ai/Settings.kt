package com.aeonlab.toolkit.hooks.items.autoreply

data class AutoReplyAiConfig(val apiKey: String, val apiBaseUrl: String, val apiPath: String,
    val model: String, val systemPrompt: String, val contextLimit: Int, val stream: Boolean)
object AutoReplySettings {
    const val DEFAULT_AI_SYSTEM_PROMPT = "test"
    const val DEFAULT_AI_API_PATH = "/chat/completions"
}
