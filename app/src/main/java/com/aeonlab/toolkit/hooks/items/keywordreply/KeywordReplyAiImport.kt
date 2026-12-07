package com.aeonlab.toolkit.hooks.items.keywordreply

import org.json.JSONObject
import java.net.URI
import java.security.MessageDigest
import java.util.Properties

/** 无副作用的智聊档案导入规划；调用方以一次配置提交应用结果，激活项始终保留。 */
internal object KeywordReplyAiImport {
    data class Plan(val profiles: JSONObject, val activeName: String, val textName: String?, val visionName: String?)

    fun plan(source: Properties, existing: JSONObject, activeName: String): Plan {
        val profiles = JSONObject(existing.toString())
        fun importProfile(prefix: String, key: String, urlKey: String, modelKey: String, promptKey: String,
                   defaultUrl: String, defaultModel: String, limit: Int): String? {
            val apiKey = source.getProperty(key, "")
            // 未配置的后端不凭空生成有效档案，也不沿用另一个后端的凭据。
            if (apiKey.isBlank()) return null
            val endpoint = endpoint(source.getProperty(urlKey, "").ifBlank { defaultUrl })
            val item = JSONObject().put("apiKey", apiKey).put("apiUrl", endpoint.first)
                .put("apiPath", endpoint.second).put("modelName", source.getProperty(modelKey, "").ifBlank { defaultModel })
                .put("systemPrompt", source.getProperty(promptKey, ""))
                .put("contextLimit", limit.coerceIn(0, 50))
            val digest = MessageDigest.getInstance("SHA-256").digest(item.keys().asSequence().sorted().joinToString("\n") { key -> JSONObject().put(key, item.get(key)).toString() }.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it.toInt() and 255) }.take(16)
            val base = "$prefix-$digest"
            var name = base
            var suffix = 2
            while (profiles.has(name)) {
                if (same(profiles.optJSONObject(name), item)) return name
                name = "$base-${suffix++}"
            }
            profiles.put(name, item)
            return name
        }
        val text = importProfile("关键词回复-旧机器人", "rai_deepseek_api_key", "rai_custom_api_url", "rai_custom_model_name",
            "rai_user_custom_persona", "https://api.deepseek.com/chat/completions", "deepseek-v4-flash",
            source.getProperty("rai_context_length", "20").toIntOrNull() ?: 20)
        val vision = importProfile("关键词回复-旧识图", "rai_vision_api_key", "rai_vision_api_url", "rai_vision_model",
            "rai_vision_prompt", "https://open.bigmodel.cn/api/paas/v4/chat/completions", "glm-4v-flash", 0)
        return Plan(profiles, activeName, text, vision)
    }

    /** 完整旧路径和查询参数原样保留，禁止自动拼接 /v1 或重写模型名。 */
    private fun endpoint(value: String): Pair<String, String> {
        val uri = URI(value.trim())
        require(uri.scheme in setOf("http", "https") && !uri.host.isNullOrBlank() && uri.userInfo == null && uri.fragment == null) {
            "旧 AI 接口地址无效，请修正后重试"
        }
        val path = uri.rawPath.orEmpty()
        require(path.isNotEmpty() && path != "/") { "旧 AI 接口缺少完整请求路径" }
        return "${uri.scheme}://${uri.rawAuthority}" to (path + (uri.rawQuery?.let { "?$it" } ?: ""))
    }

    private fun same(left: JSONObject?, right: JSONObject): Boolean = left != null &&
        left.length() == right.length() && right.keys().asSequence().all { left.has(it) && left.get(it) == right.get(it) }
}
