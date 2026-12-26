package com.aeonlab.toolkit.hooks.items.autoreply
fun main() {
    fun render(t: String) = FriendRemarkFormat.render(t, "甲{date:x}") { fmt, _ -> if (fmt == "yyMMdd") "261226" else fmt }
    check(render("{nickname}-{date:yyMMdd}") == "甲{date:x}-261226")
    check(render("渠道A") == "渠道A")
    check(render("{bad}{date:}") == "{bad}{date:}")
    check(render("{date:MM/dd}") == "MM/dd")
    println("Remark: 4 passed")
}
