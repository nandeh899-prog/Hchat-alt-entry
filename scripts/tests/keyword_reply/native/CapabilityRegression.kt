package com.aeonlab.toolkit.hooks.items.keywordreply

import java.util.Properties

/** 语音/识图/表情策略回归：只验证纯逻辑，不触网、不依赖 Android。 */
internal object CapabilityRegression {
    private var passed = 0
    private fun check(name: String, condition: Boolean) {
        if (!condition) throw AssertionError("断言失败: $name")
        passed++
    }
    fun passed(): Int = passed

    fun run() {
        tts()
        vision()
        emoji()
    }

    private fun tts() {
        val off = Properties().apply { setProperty("rai_tts_voice_reply", "false") }
        check("未开启语音回复不产生计划", KeywordReplyTtsPolicy.plan(off) == null)
        val missing = Properties().apply {
            setProperty("rai_tts_voice_reply", "true"); setProperty("rai_tts_engine", "wusheng")
        }
        check("悟声缺少密钥返回空", KeywordReplyTtsPolicy.plan(missing) == null)
        val wusheng = Properties().apply {
            setProperty("rai_tts_voice_reply", "true"); setProperty("rai_tts_engine", "wusheng")
            setProperty("rai_tts_ws_token", "t"); setProperty("rai_tts_ws_vid", "v")
        }
        val plan = KeywordReplyTtsPolicy.plan(wusheng)
        check("悟声计划引擎正确", plan?.engine == KeywordReplyTtsPolicy.Engine.WUSHENG)
        check("悟声默认预设", plan?.preset == "expressive")
        check("未知引擎回退系统", KeywordReplyTtsPolicy.engine(Properties().apply {
            setProperty("rai_tts_engine", "unknown")
        }) == KeywordReplyTtsPolicy.Engine.SYSTEM)
        check("废弃魔方配置回退系统", KeywordReplyTtsPolicy.plan(Properties().apply {
            setProperty("rai_tts_voice_reply", "true"); setProperty("rai_tts_engine", "mofang")
            setProperty("rai_tts_mf_token", "old")
        })?.engine == KeywordReplyTtsPolicy.Engine.SYSTEM)
        val edge = Properties().apply {
            setProperty("rai_tts_voice_reply", "true"); setProperty("rai_tts_engine", "ms")
        }
        check("Edge 默认音色", KeywordReplyTtsPolicy.plan(edge)?.voice == "zh-CN-XiaoxiaoNeural")
        check("语音正文去掉艾特标记",
            KeywordReplyTtsPolicy.speakable("[AtWx=wxid_a] 你好\n世界") == "你好，世界")
        check("语音正文截断上限", KeywordReplyTtsPolicy.speakable("字".repeat(900)).length == 600)
    }

    private fun vision() {
        val config = Properties().apply { setProperty("rai_vision_enabled", "true") }
        check("识图开关读取", KeywordReplyVisionPolicy.enabled(config))
        check("默认关键词命中", KeywordReplyVisionPolicy.keywordHit("帮我看下这张图", config))
        check("默认关键词不命中", !KeywordReplyVisionPolicy.keywordHit("今天天气不错", config))
        val custom = Properties().apply { setProperty("rai_vision_keyword", "识别") }
        check("自定义关键词命中", KeywordReplyVisionPolicy.keywordHit("识别一下", custom))
        check("空关键词回退默认", KeywordReplyVisionPolicy.keywordHit("看图", Properties().apply {
            setProperty("rai_vision_keyword", "")
        }))
        check("PNG MIME", KeywordReplyVisionPolicy.mime("/a/b.PNG") == "image/png")
        check("未知后缀按 JPEG", KeywordReplyVisionPolicy.mime("/a/b.heic") == "image/jpeg")
        check("data URL 前缀", KeywordReplyVisionPolicy.dataUrl("/a/b.png", "AAA").startsWith("data:image/png;base64,"))
        val body = KeywordReplyVisionPolicy.body(Properties(), "", "data:image/png;base64,AAA")
        check("默认模型", body.optString("model") == "glm-4v-flash")
        val content = body.getJSONArray("messages").getJSONObject(0).getJSONArray("content")
        check("请求体两段内容", content.length() == 2)
        check("默认提示词", content.getJSONObject(0).optString("text") == KeywordReplyVisionPolicy.DEFAULT_PROMPT)
        check("默认接口地址", KeywordReplyVisionPolicy.endpoint(Properties()) == KeywordReplyVisionPolicy.DEFAULT_URL)
        check("有原话时保留原话", KeywordReplyVisionPolicy.merge("这是什么", "一只猫").startsWith("这是什么"))
        check("无原话时生成引导", KeywordReplyVisionPolicy.merge("", "一只猫").contains("一只猫"))
    }

    private fun emoji() {
        check("中文情绪映射", KeywordReplyEmoji.category("开心") == "happy")
        check("英文情绪映射", KeywordReplyEmoji.category("sad") == "sad")
        check("无情绪返回空", KeywordReplyEmoji.category("None") == null)
        check("空串返回空", KeywordReplyEmoji.category("") == null)
        check("搜索使用中文情绪词", KeywordReplyEmoji.searchKeyword("happy") == "开心")
        check("九类情绪齐全", KeywordReplyEmoji.CHARS.size == 9)
        check("每类至少一个表情", KeywordReplyEmoji.CHARS.values.all { it.isNotEmpty() })
    }
}