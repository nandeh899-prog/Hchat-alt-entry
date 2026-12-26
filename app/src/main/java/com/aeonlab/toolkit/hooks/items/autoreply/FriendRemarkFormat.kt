package com.aeonlab.toolkit.hooks.items.autoreply

internal object FriendRemarkFormat {
    private val token = Regex("""\{(?:nickname|date:([^{}]{1,48}))\}""")
    fun render(text: String, nickname: String, date: (String, String) -> String): String =
        token.replace(text) { match ->
            if (match.value == "{nickname}") nickname else date(match.groupValues[1], "yyMMdd")
        }
}
