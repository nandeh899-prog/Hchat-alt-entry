package com.aeonlab.toolkit.hooks.items.keywordreply

import org.json.JSONArray
import org.json.JSONObject
import java.util.Properties

/** 识图请求构造与触发判定；不依赖 Android，便于 JVM 回归。 */
internal object KeywordReplyVisionPolicy {
    const val DEFAULT_URL = "https://open.bigmodel.cn/api/paas/v4/chat/completions"
    const val DEFAULT_MODEL = "glm-4v-flash"
    const val DEFAULT_PROMPT = "请描述这张图片的内容。"
    const val DEFAULT_KEYWORD = "图片,照片,识图,看图,发图,看下,看看,图呢,识别图片,读图"

    fun enabled(config: Properties): Boolean = config.getProperty("rai_vision_enabled", "false").equals("true", true)

    /** 关键词命中才把图片并入提问；空关键词表示不按关键词触发。 */
    fun keywordHit(text: String, config: Properties): Boolean {
        val raw = config.getProperty("rai_vision_keyword", DEFAULT_KEYWORD).ifBlank { DEFAULT_KEYWORD }
        return raw.split(',', '，').map(String::trim).filter(String::isNotEmpty).any(text::contains)
    }

    fun mime(path: String): String = when (path.substringAfterLast('.', "").lowercase()) {
        "png" -> "image/png"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "bmp" -> "image/bmp"
        else -> "image/jpeg"
    }

    fun dataUrl(path: String, base64: String): String = "data:" + mime(path) + ";base64," + base64

    /** 与旧插件一致的请求体：文本 + image_url 两段内容。 */
    fun body(config: Properties, prompt: String, dataUrl: String): JSONObject {
        val model = config.getProperty("rai_vision_model", "").ifBlank { DEFAULT_MODEL }
        val content = JSONArray()
            .put(JSONObject().put("type", "text").put("text", prompt.ifBlank { DEFAULT_PROMPT }))
            .put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", dataUrl)))
        return JSONObject()
            .put("model", model)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", content)))
            .put("max_tokens", 800)
            .put("temperature", 0.7)
    }

    fun endpoint(config: Properties): String =
        config.getProperty("rai_vision_api_url", "").ifBlank { DEFAULT_URL }

    fun apiKey(config: Properties): String = config.getProperty("rai_vision_api_key", "").trim()

    /** 识图结果并入正文时保留来源标记，便于模型区分图片描述与用户原话。 */
    fun merge(userText: String, description: String): String = when {
        userText.isBlank() -> "[用户发来一张图片，图片识别结果如下：] " + description +
            "\n请结合当前聊天上下文，像朋友一样自然回应这张图片。"
        else -> userText + "\n[附带的图片内容识别结果] " + description
    }
}