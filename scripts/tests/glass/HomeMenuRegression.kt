package com.aeonlab.toolkit.hooks.items.chatmenulayout

fun main() {
    val launcher = "com.tencent.mm.ui.LauncherUI"
    var checks = 0
    fun expect(value: Boolean) { checks++; check(value) { "home menu $checks" } }
    fun ok(name: String = launcher, x: Int = 640, y: Int = 140, w: Int = 420) =
        HomeMenuPolicy.eligible(name, 1080, 2400, x, y, w)
    expect(ok())
    expect(ok("com.tencent.mm.ui.HomeUI"))
    expect(!ok("com.tencent.mm.ui.chatting.ChattingUI"))
    expect(!ok(x = 0))
    expect(!ok(x = 0, w = 1080))
    expect(!ok(y = -1))
    expect(!ok(y = 801))
    expect(!ok(w = 0))
    expect(!ok(w = 1081))
    expect(!ok(x = 370))
    val standard = listOf("发起群聊", "添加朋友", "扫一扫", "收付款")
    expect(HomeMenuPolicy.matches(standard))
    expect(HomeMenuPolicy.matches(standard.take(3)))
    expect(HomeMenuPolicy.matches(standard + "工具箱"))
    expect(!HomeMenuPolicy.matches(standard.take(2)))
    expect(!HomeMenuPolicy.matches(List(5) { "扫一扫" }))
    expect(!HomeMenuPolicy.matches(standard + List(9) { "其他" }))
    expect(!HomeMenuPolicy.matches(listOf("撤回", "多选", "引用", "扫一扫")))
    expect(!HomeMenuPolicy.matches(listOf("添加朋友", "扫一扫", "收付款记录")))
    println("Home menu: $checks checks passed")
}
