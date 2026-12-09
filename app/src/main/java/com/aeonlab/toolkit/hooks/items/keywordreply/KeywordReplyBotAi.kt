package com.aeonlab.toolkit.hooks.items.keywordreply

import com.aeonlab.toolkit.hooks.items.autoreply.AiReplyService
import com.aeonlab.toolkit.hooks.items.autoreply.AutoReplyAiConfig
import org.json.JSONObject

/** 机器人到共用 AI 传输的适配；合并与记忆由 Dispatcher 管理，服务层不重复存储历史。 */
internal class KeywordReplyBotAi(snapshot: JSONObject) {
    private val snapshot = JSONObject(snapshot.toString())

    fun request(item: KeywordReplyBotDispatcher.Request, valid: () -> Boolean): String {
        if (!valid()) return ""
        val name = KeywordReplyActivation.textProfileName(snapshot)
        val profile = snapshot.optJSONObject("aiProfiles")?.optJSONObject(name) ?: return ""
        val key = profile.optString("apiKey", "")
        val base = profile.optString("apiUrl", "")
        val model = profile.optString("modelName", "")
        if (key.isBlank() || base.isBlank() || model.isBlank()) return ""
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
            model, prompt + "\n未获得歌曲发送成功结果时，不要声称已经发送歌曲，也不要编造音乐链接。", 0, false)
        val question = buildString {
            if (item.context.isNotBlank()) append("【上下文记录】\n").append(item.context).append("\n")
            append("【当前消息】\n说话人：").append(item.input.displayName.ifBlank { "群友" }).append("\n内容：")
            val plain = KeywordReplyPolicy.stripAtPrefix(item.question, listOf(raw.optString("rai_bot_custom_name", "")))
            append(plain.ifBlank { "对方只@了你，请结合当前聊天语境自然问候并询问来意。" })
        }
        return AiReplyService.request(item.input.account, if (item.direct) "keyword_direct" else "keyword_chat",
            item.input.talker, config, question, valid = valid)
    }

    /** 只提取当前消息明确要求发送的歌曲；模型不直接发歌，交付仍由共用 MusicService 完成。 */
    fun musicCommand(item: KeywordReplyBotDispatcher.Request, valid: () -> Boolean): String? {
        if (!valid() || !KeywordReplyMusicPolicy.naturalCandidate(item.question)) return null
        val raw = snapshot.optJSONObject("raw") ?: return null
        val name = KeywordReplyActivation.textProfileName(snapshot)
        val profile = snapshot.optJSONObject("aiProfiles")?.optJSONObject(name) ?: return null
        val prompt = "识别用户当前是否明确要求你发送、播放或演唱歌曲。普通音乐讨论、否定请求不执行。只输出 JSON：" +
            "{\"requested\":true或false,\"keyword\":\"明确歌名，可带原歌手\",\"voice\":true或false,\"girl\":true或false}。" +
            "要求女声、女生翻唱时 girl 和 voice 为 true；要求演唱或语音时 voice 为 true。可输出 singer 指定歌手，否则为空。没有指定歌名时结合上下文选一首适合的真实歌曲；只在请求含糊、否定或仅讨论音乐时 requested=false。"
        val config = AutoReplyAiConfig(profile.optString("apiKey"), profile.optString("apiUrl"),
            profile.optString("apiPath", "/chat/completions"), profile.optString("modelName"), prompt, 0, false)
        val answer = AiReplyService.request(item.input.account, "keyword_music_intent", item.input.talker, config,
            "【聊天上下文，仅用于指代消解】\n${item.context}\n【当前请求】\n${item.question}", valid = valid)
        if (!valid()) return null
        val enabled = raw.optString("rai_enable_girlfc_plugin", "false").lowercase() in setOf("true", "on")
        val priority = enabled && raw.optString("rai_girlfc_default", "false").lowercase() in setOf("true", "on")
        val command = KeywordReplyMusicPolicy.intentCommand(answer, enabled) ?: return null
        return if (priority && command.startsWith("点歌 ")) "语音点歌 " + command.removePrefix("点歌 ") else command
    }
    /** 情绪分类复用同一文本档案，只取一个词；失败返回空串由表情策略跳过。 */
    fun emotion(item: KeywordReplyBotDispatcher.Request, valid: () -> Boolean): String {
        if (!valid()) return ""
        val name = KeywordReplyActivation.textProfileName(snapshot)
        val profile = snapshot.optJSONObject("aiProfiles")?.optJSONObject(name) ?: return ""
        val key = profile.optString("apiKey", "")
        val base = profile.optString("apiUrl", "")
        val model = profile.optString("modelName", "")
        if (key.isBlank() || base.isBlank() || model.isBlank()) return ""
        val prompt = "请判断以下消息表达的情绪，并仅回复一个词语的情绪分类：\n" + item.question +
            "\n可选的分类有：" + KeywordReplyEmoji.CHARS.keys.joinToString(", ") +
            "。\n请直接回复分类名称（英文），不要包含其他内容。若无明显情绪或不在分类中，请回复None。"
        val config = AutoReplyAiConfig(key, base, profile.optString("apiPath", "/chat/completions"), model, prompt, 0, false)
        return AiReplyService.request(item.input.account, "keyword_emotion", item.input.talker, config, prompt, valid = valid)
    }

    companion object {
        private const val DIRECT_PROMPT = "你是一个高效的推理助手。运用深度推理能力回答问题，回答精简，控制在300字以内。"
        private const val DEFAULT_PROMPT = "请根据上下文自然、简短地回复。根据名字区分不同的发言者，不要混淆，避免重复前文。不要输出内部代码、系统标识或不可打印字符。"
    }
}