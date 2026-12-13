package com.aeonlab.toolkit.hooks.items.keywordreply

import com.aeonlab.toolkit.hooks.items.autoreply.AiReplyService
import com.aeonlab.toolkit.hooks.items.autoreply.AutoReplyAiConfig
import org.json.JSONObject

/** 机器人到共用 AI 传输的适配；合并与记忆由 Dispatcher 管理，服务层不重复存储历史。 */
internal class KeywordReplyBotAi(snapshot: JSONObject,
    private val xiaozhi: ((String, String, String, () -> Boolean) -> String)? = null
) {
    private val snapshot = JSONObject(snapshot.toString())

    private val useXiaozhi = this.snapshot.optJSONObject("raw")?.optString("rai_use_xiaozhi", "false").equals("true", true)
    private fun profile(): JSONObject? = snapshot.optJSONObject("aiProfiles")?.optJSONObject(KeywordReplyActivation.textProfileName(snapshot))
        ?: if (useXiaozhi) JSONObject() else null
    private fun ask(item: KeywordReplyBotDispatcher.Request, config: AutoReplyAiConfig, question: String,
        purpose: String, valid: () -> Boolean): String {
        if (!valid()) return ""
        val answer = if (useXiaozhi) xiaozhi?.invoke(item.input.talker, purpose,
            config.systemPrompt + "\n" + question, valid).orEmpty()
        else AiReplyService.request(item.input.account, purpose, item.input.talker, config, question, valid = valid)
        if (!valid()) return ""
        if (answer.isNotBlank() || !useXiaozhi) return answer
        // 小智无文本时只允许使用已配置的文本档案回退一次，不重放有发送副作用的工具。
        if (config.apiKey.isNotBlank() && config.apiBaseUrl.isNotBlank() && config.model.isNotBlank()) {
            com.aeonlab.toolkit.utils.HLog.e("[AeonLab:KeywordReply] 小智未返回文本，改用已选文本 AI 档案")
            val fallback = AiReplyService.request(item.input.account, purpose + "_fallback", item.input.talker, config, question, valid = valid)
            if (!valid()) return ""
            if (fallback.isNotBlank()) return fallback
            return "小智和备用文本 AI 均未返回可用结果，请检查连接后重试。"
        }
        com.aeonlab.toolkit.utils.HLog.e("[AeonLab:KeywordReply] 小智未返回文本，且没有可用的文本 AI 回退档案")
        return "小智这次未返回可用结果，请检查小智连接或提问语音配置后重试。"
    }
    fun request(item: KeywordReplyBotDispatcher.Request, valid: () -> Boolean): String {
        if (!valid()) return ""
        val profile = profile() ?: return ""
        val key = profile.optString("apiKey", "")
        val base = profile.optString("apiUrl", "")
        val model = profile.optString("modelName", "")
        if (!useXiaozhi && (key.isBlank() || base.isBlank() || model.isBlank())) return ""
        val raw = snapshot.optJSONObject("raw") ?: return ""
        val prompt = if (item.direct) DIRECT_PROMPT else buildString {
            val name = raw.optString("rai_bot_custom_name", "")
            if (name.isNotBlank()) append("你的称呼是：").append(name).append("。\n")
            val custom = snapshot.optJSONObject("conversationSettings")?.optJSONObject(item.input.talker)?.optString("custom_prompt", "").orEmpty()
            if (custom.isNotBlank()) append(custom)
            else {
                append(DEFAULT_PROMPT)
                val persona = profile.optString("systemPrompt", "")
                if (persona.isNotBlank()) append("\n用户具体人设：\n").append(persona)
            }
        }
        val config = AutoReplyAiConfig(key, base, profile.optString("apiPath", "/chat/completions"),
            model, prompt + "\n未获得歌曲发送成功结果时，不要声称已经发送歌曲，也不要编造音乐链接。" +
                if (!item.direct && raw.optString("rai_enable_music_plugin", "false").equals("true", true))
                    "\n" + KeywordReplyMusicPolicy.actionPrompt else "", 0, false)
        val question = buildString {
            if (item.context.isNotBlank()) append("【上下文记录】\n").append(item.context).append("\n")
            append("【当前消息】\n说话人：").append(item.input.displayName.ifBlank { "群友" }).append("\n内容：")
            val plain = KeywordReplyPolicy.stripAtPrefix(item.question, listOf(raw.optString("rai_bot_custom_name", "")))
            append(plain.ifBlank { "对方只@了你，请结合当前聊天语境自然问候并询问来意。" })
        }
        return ask(item, config, question, if (item.direct) "keyword_direct" else "keyword_chat", valid)
    }

    /** 情绪分类复用同一文本档案，只取一个词；失败返回空串由表情策略跳过。 */
    fun emotion(item: KeywordReplyBotDispatcher.Request, valid: () -> Boolean): String {
        if (!valid()) return ""
        val profile = profile() ?: return ""
        val key = profile.optString("apiKey", "")
        val base = profile.optString("apiUrl", "")
        val model = profile.optString("modelName", "")
        if (!useXiaozhi && (key.isBlank() || base.isBlank() || model.isBlank())) return ""
        val prompt = "请判断以下消息表达的情绪，并仅回复一个词语的情绪分类：\n" + item.question +
            "\n可选的分类有：" + KeywordReplyEmoji.CHARS.keys.joinToString(", ") +
            "。\n请直接回复分类名称（英文），不要包含其他内容。若无明显情绪或不在分类中，请回复None。"
        val config = AutoReplyAiConfig(key, base, profile.optString("apiPath", "/chat/completions"), model, prompt, 0, false)
        return ask(item, config, prompt, "keyword_emotion", valid)
    }

    companion object {
        private const val DIRECT_PROMPT = "你是一个高效的推理助手。运用深度推理能力回答问题，回答精简，控制在300字以内。"
        private const val DEFAULT_PROMPT = "请根据上下文自然、简短地回复。根据名字区分不同的发言者，不要混淆，避免重复前文。不要输出内部代码、系统标识或不可打印字符。"
    }
}
