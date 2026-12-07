package com.aeonlab.toolkit.hooks.items.keywordreply

import java.util.Properties

/** 机器人触发与群上下文策略；不发网络请求，不注册第二个消息入口。 */
internal class KeywordReplyBotPolicy(private val now: () -> Long = System::currentTimeMillis,
    private val random: () -> Double = Math::random) {
    enum class Kind { NONE, RESET_DIRECT, DIRECT, CHAT }
    data class Decision(val kind: Kind, val question: String = "", val mergeDelayMs: Long = 1000L)
    data class Record(val sender: String, val name: String, val text: String, val time: Long)
    private data class State(val records: MutableList<Record> = ArrayList(), var focus: String = "", var focusUntil: Long = 0)
    private val conversations = HashMap<String, State>()
    private var account = ""

    @Synchronized fun clear() { conversations.clear(); account = "" }

    @Synchronized fun clearConversation(currentAccount: String, talker: String) {
        if (account == currentAccount) conversations.remove(talker)
    }

    private fun state(input: KeywordReplyPolicy.Input): State? {
        if (input.account.isBlank() || input.talker.isBlank()) return null
        if (account != input.account) { conversations.clear(); account = input.account }
        return conversations[input.talker] ?: if (conversations.size < 128) State().also { conversations[input.talker] = it } else null
    }

    fun shortcut(text: String): Decision? {
        val query = when {
            text.startsWith("&") -> text.substring(1).trim()
            text.startsWith("ask ", true) -> text.substring(4).trim()
            else -> return null
        }
        if (query.isBlank()) return Decision(Kind.NONE)
        return if (text.startsWith("&") && (query.equals("new", true) || query.equals("reset", true) || query == "清除"))
            Decision(Kind.RESET_DIRECT) else Decision(Kind.DIRECT, query, 500L)
    }

    @Synchronized fun decide(config: Properties, input: KeywordReplyPolicy.Input, permitted: Boolean = true): Decision {
        if (!permitted || input.sender.isBlank() || input.account.isBlank() || input.talker.isBlank()) return Decision(Kind.NONE)
        shortcut(input.content)?.let { return it }
        if (input.sender == input.account) return Decision(Kind.NONE)
        val state = state(input) ?: return Decision(Kind.NONE)
        remember(config, input, input.content)
        val content = input.content
        val botName = config.getProperty("rai_bot_custom_name", "")
        val namedBot = input.group && botName.isNotBlank()
        val nameMentioned = namedBot && content.contains(botName)
        val hash = content.startsWith('#')
        val mentionsOther = (content.contains('@') || content.contains('\u2005')) && !input.atMe
        val time = now()
        val focus = state.focus == input.sender && time < state.focusUntil
        val trigger = when {
            input.atMe || hash || nameMentioned -> true
            focus && !mentionsOther -> true
            namedBot -> false
            else -> chance(config.getProperty("rai_random_probability", "0").toIntOrNull() ?: 0)
        }
        if (!trigger) return Decision(Kind.NONE)
        if (input.atMe || hash || nameMentioned || focus) {
            state.focus = input.sender
            state.focusUntil = time + 60_000L
        }
        return Decision(Kind.CHAT, if (hash) content.substring(1).trim() else content)
    }

    @Synchronized fun remember(config: Properties, input: KeywordReplyPolicy.Input, text: String, name: String = input.displayName) {
        val state = state(input) ?: return
        val limit = (config.getProperty("rai_context_length", "20").toIntOrNull() ?: 20).coerceIn(1, 500)
        prune(state, config)
        state.records += Record(input.sender, name.ifBlank { "群友" }, text.take(16_384), now())
        while (state.records.size > limit) state.records.removeAt(0)
    }

    @Synchronized fun context(config: Properties, input: KeywordReplyPolicy.Input): String {
        val state = state(input) ?: return ""
        prune(state, config)
        return state.records.joinToString("\n") { "${if (it.sender == input.account) "我" else it.name}: ${it.text}" }
    }

    private fun prune(state: State, config: Properties) {
        val minutes = (config.getProperty("rai_context_expire_minutes", "30").toLongOrNull() ?: 30).coerceIn(1, 525_600)
        val time = now()
        state.records.removeAll { it.time > time || time - it.time > minutes * 60_000L }
    }

    fun chance(percent: Int): Boolean = percent > 0 && random() * 100 < percent.coerceAtMost(100)
}