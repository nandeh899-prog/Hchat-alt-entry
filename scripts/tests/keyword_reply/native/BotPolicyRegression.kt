package com.aeonlab.toolkit.hooks.items.keywordreply
import java.util.Properties
fun runBotPolicyRegression(): Int {
    var checks = 0
    fun verify(ok: Boolean) { check(ok) { "bot policy ${checks + 1}" }; checks++ }
    var now = 1_000_000L
    val bot = KeywordReplyBotPolicy({ now }, { 0.5 })
    val config = Properties()
    val input = KeywordReplyPolicy.Input("self", "room@chatroom", "member", "hello", true, false, false, false, true, "", 720, 0, "成员")
    fun decision(value: KeywordReplyPolicy.Input = input) = bot.decide(config, value)
    verify(bot.shortcut("&new")!!.kind == KeywordReplyBotPolicy.Kind.RESET_DIRECT)
    verify(bot.shortcut("&清除")!!.kind == KeywordReplyBotPolicy.Kind.RESET_DIRECT)
    verify(bot.shortcut("ASK hello")!!.question == "hello")
    verify(bot.shortcut("&hello")!!.mergeDelayMs == 500L)
    verify(bot.shortcut("普通消息") == null)
    verify(decision().kind == KeywordReplyBotPolicy.Kind.NONE)
    verify(bot.context(config, input) == "成员: hello")
    verify(decision(input.copy(atMe = true)).kind == KeywordReplyBotPolicy.Kind.CHAT)
    verify(decision(input.copy(content = "后续")).kind == KeywordReplyBotPolicy.Kind.CHAT)
    verify(decision(input.copy(content = "@其他人 hello")).kind == KeywordReplyBotPolicy.Kind.NONE)
    verify(decision(input.copy(sender = "other")).kind == KeywordReplyBotPolicy.Kind.NONE)
    now += 60_001L
    verify(decision().kind == KeywordReplyBotPolicy.Kind.NONE)
    verify(decision(input.copy(content = "#问题")).question == "问题")
    bot.clear()
    config.setProperty("rai_random_probability", "51")
    verify(decision().kind == KeywordReplyBotPolicy.Kind.CHAT)
    config.setProperty("rai_random_probability", "50")
    verify(decision().kind == KeywordReplyBotPolicy.Kind.NONE)
    config.setProperty("rai_random_probability", "100")
    config.setProperty("rai_bot_custom_name", "小助手")
    verify(decision().kind == KeywordReplyBotPolicy.Kind.NONE)
    verify(decision(input.copy(content = "小助手你好")).kind == KeywordReplyBotPolicy.Kind.CHAT)
    verify(decision(input.copy(talker = "private", group = false)).kind == KeywordReplyBotPolicy.Kind.CHAT)
    verify(bot.decide(config, input.copy(content = "&hello"), false).kind == KeywordReplyBotPolicy.Kind.NONE)
    config.setProperty("rai_context_length", "2")
    bot.clear()
    bot.remember(config, input, "一")
    bot.remember(config, input, "二")
    bot.remember(config, input.copy(sender = "self"), "三")
    verify(bot.context(config, input) == "成员: 二\n我: 三")
    verify(bot.context(config, input.copy(talker = "another")).isEmpty())
    verify(bot.context(config, input.copy(account = "new-self")).isEmpty())
    verify(bot.context(config, input).isEmpty())
    bot.remember(config, input, "过期")
    config.setProperty("rai_context_expire_minutes", "1")
    now += 60_001L
    verify(bot.context(config, input).isEmpty())
    bot.remember(config, input, "未来")
    now -= 1000L
    verify(bot.context(config, input).isEmpty())
    return checks
}