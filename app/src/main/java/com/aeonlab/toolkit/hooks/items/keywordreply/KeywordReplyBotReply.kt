package com.aeonlab.toolkit.hooks.items.keywordreply

import java.util.Properties

/** AI 回答交付策略；直接提问沿用纯文本，引用发送失败时回退文本。 */
internal class KeywordReplyBotReply(
    config: Properties,
    private val text: (KeywordReplyPolicy.Input, String, () -> Boolean) -> Boolean,
    private val quote: (KeywordReplyPolicy.Input, String, () -> Boolean) -> Boolean,
    private val voice: (KeywordReplyPolicy.Input, String, () -> Boolean) -> Boolean = { _, _, _ -> false },
    private val random: () -> Int = { java.util.concurrent.ThreadLocalRandom.current().nextInt(100) }
) {
    private val quoteEnabled = config.getProperty("rai_enable_quote_reply", "false").equals("true", true)
    private val probability = (config.getProperty("rai_quote_reply_probability", "50").toIntOrNull() ?: 50).coerceIn(0, 100)
    private val voiceEnabled = config.getProperty("rai_tts_voice_reply", "false").equals("true", true)

    fun send(request: KeywordReplyBotDispatcher.Request, answer: String, valid: () -> Boolean): Boolean {
        if (answer.isBlank() || !valid()) return false
        val input = request.input
        // 语音回复优先于文本；合成或发送失败时继续走文本，不产生重复副作用。
        if (voiceEnabled && !request.direct && valid() && voice(input, answer, valid)) return true
        if (!request.direct && quoteEnabled && input.messageId > 0 && random() < probability) {
            if (!valid()) return false
            if (quote(input, answer, valid)) return true
        }
        return valid() && text(input, answer, valid)
    }
}
