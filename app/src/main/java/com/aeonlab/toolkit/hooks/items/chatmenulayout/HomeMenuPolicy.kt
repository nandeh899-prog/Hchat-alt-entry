package com.aeonlab.toolkit.hooks.items.chatmenulayout

internal object HomeMenuPolicy {
    private val labels = setOf("发起群聊", "添加朋友", "扫一扫", "收付款", "帮助与反馈")
    fun known(text: String) = text in labels

    fun eligible(activity: String, width: Int, height: Int, x: Int, y: Int, popupWidth: Int): Boolean {
        if (activity != "com.tencent.mm.ui.LauncherUI" && activity != "com.tencent.mm.ui.HomeUI") return false
        if (width <= 0 || height <= 0 || popupWidth !in 1..width) return false
        return x >= 0 && x + popupWidth / 2 > width / 2 &&
            x + popupWidth >= width * 0.75f && y in 0..(height / 3)
    }

    fun matches(items: List<String>): Boolean =
        items.size in 3..12 && items.filter(::known).distinct().size >= 3
}
