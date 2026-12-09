package com.aeonlab.toolkit.hooks.items.keywordreply

import android.content.Context
import org.json.JSONObject
import java.util.Properties

/** 生产运行端装配：识图与机器人实现只在这里注入，运行端保持无 Android 依赖。 */
internal object KeywordReplyRuntimeFactory {
    fun create(context: Context, snapshot: JSONObject, enabled: () -> Boolean): KeywordReplyNativeRuntime {
        val host = context.applicationContext ?: context
        val config = Properties().apply {
            val raw = snapshot.getJSONObject("raw")
            raw.keys().forEach { setProperty(it, raw.getString(it)) }
        }
        val vision = if (KeywordReplyVisionPolicy.enabled(config)) KeywordReplyVision(config) else null
        val describe: ((String, () -> Boolean) -> String?)? = vision?.let { engine ->
            { path, valid -> engine.describe(path, valid) }
        }
        val issues = KeywordReplyActivation.issues(snapshot)
        require(issues.isEmpty()) { issues.joinToString("；") }
        val active = JSONObject(snapshot.toString()).put("activationReady", true)
        return KeywordReplyNativeRuntime(host, active, enabled, KeywordReplyBotFactory::create, describe,
            { message -> com.aeonlab.toolkit.hooks.api.message.WeChatRetransmitPayloadFactory
                .build(message, null)?.fileName.orEmpty() })
    }
}