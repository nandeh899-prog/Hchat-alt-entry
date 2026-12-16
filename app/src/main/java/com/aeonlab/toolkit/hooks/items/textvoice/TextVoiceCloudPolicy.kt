package com.aeonlab.toolkit.hooks.items.textvoice

import com.aeonlab.toolkit.hooks.items.keywordreply.KeywordReplyTtsPolicy
import java.util.Properties

/** 文本转语音独立保存参数，复用关键词回复合成计划。 */
internal object TextVoiceCloudPolicy {
    val engines = setOf("wusheng", "fa", "ms")
    fun plan(engine: String, config: Properties, english: Boolean = false): KeywordReplyTtsPolicy.Plan? {
        if (engine !in engines) return null
        val copy = Properties().apply {
            putAll(config)
            setProperty("rai_tts_voice_reply", "true")
            setProperty("rai_tts_module_online", "false")
            setProperty("rai_tts_engine", engine)
            if (english && engine == "ms") setProperty("rai_tts_ms_vid", "en-US-GuyNeural")
        }
        return KeywordReplyTtsPolicy.plan(copy) ?: error(if (engine == "wusheng") "请先填写文本转语音的悟声密钥" else "请先填写文本转语音的轩心云密钥")
    }
}
