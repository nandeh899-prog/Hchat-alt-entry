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
