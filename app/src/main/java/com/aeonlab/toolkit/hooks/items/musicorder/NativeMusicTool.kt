package com.aeonlab.toolkit.hooks.items.musicorder

/** 小智工具及自然语言兜底共用适配器；同步返回发送结果，生命周期由调用方提供。 */
internal class NativeMusicTool(
    private val service: MusicService,
    private val account: String,
    private val currentAccount: () -> String,
    private val active: () -> Boolean
) {
    fun send(talker: String, keyword: String, valid: () -> Boolean = { true }): MusicService.Result {
        val current = { account.isNotBlank() && currentAccount() == account && active() && valid() }
        if (!current()) return MusicService.Result(error = "请求已失效")
        return service.send(talker, account, MusicKeyword.toolQuery(keyword), platform = service.configuredPlatform(),
            card = true, voice = false, valid = current)
    }
}
