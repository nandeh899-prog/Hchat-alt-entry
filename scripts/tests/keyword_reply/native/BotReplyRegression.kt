package com.aeonlab.toolkit.hooks.items.keywordreply

import java.util.Properties

fun runBotReplyRegression(): Int {
    var checks = 0
    fun verify(ok: Boolean, name: String) { check(ok) { name }; checks++ }
    val config = Properties().apply {
        setProperty("rai_enable_quote_reply", "true")
        setProperty("rai_quote_reply_probability", "100")
    }
    val input = KeywordReplyPolicy.Input("self", "room", "other", "你好", true, true, false,
        false, true, "", 0, 0, messageId = 123L)
    val request = KeywordReplyBotDispatcher.Request(input, false, "你好", "")
    var texts = 0
    var quotes = 0
    var quoteOk = true
    var valid = true
    var cancelInQuote = false
    fun responder(p: Properties = config, roll: Int = 0) = KeywordReplyBotReply(p,
        { event, answer, live -> check(event.messageId == 123L || event.messageId == 0L); check(answer == "回答")
            if (live()) { texts++; true } else false },
        { event, _, live -> check(event.messageId == 123L)
            if (live()) { quotes++; if (cancelInQuote) valid = false; quoteOk } else false }, random = { roll })
    verify(responder().send(request, "回答") { valid } && quotes == 1 && texts == 0, "quoted reply uses original id")
    quoteOk = false
    verify(responder().send(request, "回答") { valid } && quotes == 2 && texts == 1, "quote failure falls back once")
    verify(responder().send(request.copy(direct = true), "回答") { valid } && quotes == 2 && texts == 2, "direct request remains text")
    verify(responder().send(request.copy(input = input.copy(messageId = 0)), "回答") { valid } && quotes == 2 && texts == 3,
        "missing source id uses text")
    config.setProperty("rai_quote_reply_probability", "0")
    verify(responder().send(request, "回答") { valid } && quotes == 2 && texts == 4, "zero probability never quotes")
    config.setProperty("rai_quote_reply_probability", "50")
    verify(responder(roll = 50).send(request, "回答") { valid } && quotes == 2 && texts == 5, "probability upper boundary excluded")
    config.setProperty("rai_quote_reply_probability", "100")
    valid = false
    verify(!responder().send(request, "回答") { valid } && quotes == 2 && texts == 5, "canceled reply has no side effects")
    valid = true
    cancelInQuote = true
    verify(!responder().send(request, "回答") { valid } && quotes == 3 && texts == 5, "cancellation during failed quote prevents fallback")
    valid = true
    verify(!responder().send(request, " ") { valid } && quotes == 3 && texts == 5, "blank reply ignored")
    return checks
}
