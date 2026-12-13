package com.aeonlab.toolkit.hooks.items.keywordreply
import java.util.Properties
fun runMusicPolicyRegression(): Int {
    var checks = 0
    fun verify(value: Boolean) { check(value) { "music policy ${checks + 1}" }; checks++ }
    val p = Properties()
    val normal = KeywordReplyMusicPolicy.parse("点歌 偏爱&歌手", p)!!
    verify(normal.keyword == "偏爱" && normal.singer == "歌手" && !normal.voice)
    verify(normal.platforms == KeywordReplyMusicPolicy.sources)
    verify(KeywordReplyMusicPolicy.parse("酷狗点歌 偏爱", p)!!.platforms.first() == "kugou")
    p.setProperty("music_auto_fallback_enabled", "false")
    verify(KeywordReplyMusicPolicy.parse("酷狗点歌 偏爱", p)!!.platforms == listOf("kugou"))
    p.setProperty("kugou_switch", "false")
    verify(KeywordReplyMusicPolicy.parse("酷狗点歌 偏爱", p) == null)
    verify("kugou" !in KeywordReplyMusicPolicy.parse("点歌 偏爱", p)!!.platforms)
    p.setProperty("music_auto_fallback_enabled", "true")
    verify("kugou" in KeywordReplyMusicPolicy.parse("点歌 偏爱", p)!!.platforms)
    p.setProperty("card_music_commands", "播放，搜索\n我要听")
    p.setProperty("voice_music_commands", "语音，听歌")
    verify(KeywordReplyMusicPolicy.parse("我要听 偏爱", p)!!.keyword == "偏爱")
    verify(KeywordReplyMusicPolicy.parse("听歌 偏爱", p)!!.voice)
    verify(KeywordReplyMusicPolicy.parse("点歌 偏爱", p) != null)
    verify(KeywordReplyMusicPolicy.parse("点歌 &歌手", p) == null)
    verify(KeywordReplyMusicPolicy.parse("普通聊天", p) == null)
    verify(KeywordReplyMusicPolicy.actionCommand("推荐给你[MUSIC:晴天 周杰伦]", false) == "点歌 晴天 周杰伦")
    verify(KeywordReplyMusicPolicy.actionCommand("[MUSIC_VOICE:心太软]", false) == "语音点歌 心太软")
    verify(KeywordReplyMusicPolicy.actionCommand("[MUSIC_GIRL:晴天]", true) == "语音点歌 女生翻唱 晴天")
    verify(KeywordReplyMusicPolicy.actionCommand("[MUSIC_GIRL:晴天]", false) == "语音点歌 晴天")
    verify(KeywordReplyMusicPolicy.actionCommand("[MUSIC:晴天]", false, true) == "语音点歌 晴天")
    verify(KeywordReplyMusicPolicy.actionCommand("[MUSIC:Search music]", false) == null)
    verify(KeywordReplyMusicPolicy.actionCommand("[MUSIC:https://test/song]", false) == null)
    verify(KeywordReplyMusicPolicy.actionCommand("普通聊天", false) == null)
    verify(KeywordReplyMusicPolicy.withoutActions("好的[MUSIC:晴天]") == "好的")
    verify(KeywordReplyMusicPolicy.actionPrompt.contains("上下文") && KeywordReplyMusicPolicy.actionPrompt.contains("推荐"))
    // 意图解析：翻唱开关决定 girl，语音失败由上层回退卡片。
    val intentConfig = Properties().apply { setProperty("rai_enable_girlfc_plugin", "true") }
    val girlAnswer = "{\"requested\":true,\"keyword\":\"晴天\",\"voice\":true,\"girl\":true}"
    verify(KeywordReplyMusicPolicy.intentCommand(girlAnswer, true) == "语音点歌 女生翻唱 晴天")
    verify(KeywordReplyMusicPolicy.intentCommand(girlAnswer, false) == "语音点歌 晴天")
    val cardAnswer = "{\"requested\":true,\"keyword\":\"晴天\",\"voice\":false,\"girl\":false}"
    verify(KeywordReplyMusicPolicy.intentCommand(cardAnswer, true) == "点歌 晴天")
    verify(KeywordReplyMusicPolicy.intentCommand("{\"requested\":false}", true) == null)
    verify(KeywordReplyMusicPolicy.intentCommand("{\"requested\":true,\"keyword\":\"\"}", true) == null)
    verify(KeywordReplyMusicPolicy.intentCommand("{\"requested\":true,\"keyword\":\"晴天\",\"singer\":\"周杰伦\"}", true) == "点歌 晴天&周杰伦")
    // 翻唱默认开启时，语音计划优先 girlfc，失败后仍有其它源可回退。
    val girlPlan = KeywordReplyMusicPolicy.voicePlan("晴天", Properties().apply {
        setProperty("rai_enable_girlfc_plugin", "true"); setProperty("rai_girlfc_default", "true") })
    verify(girlPlan.sources.first() == "girlfc" && girlPlan.sources.size > 1)
    val attempted = mutableListOf<String>()
    verify(KeywordReplyMusicPolicy.execute(normal, { true }) { source, _, valid -> attempted += source; valid() && source == "qq" })
    verify(attempted == listOf("netease", "qq"))
    attempted.clear()
    verify(!KeywordReplyMusicPolicy.execute(normal, { false }) { source, _, _ -> attempted += source; true } && attempted.isEmpty())
    var active = true
    verify(!KeywordReplyMusicPolicy.execute(normal, { active }) { source, _, _ -> attempted += source; active = false; false })
    verify(attempted == listOf("netease"))
    return checks
}
