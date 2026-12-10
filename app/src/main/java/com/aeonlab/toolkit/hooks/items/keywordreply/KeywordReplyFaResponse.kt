package com.aeonlab.toolkit.hooks.items.keywordreply
import org.json.JSONObject
/** Reject service error audio instead of playing it as a successful synthesis. */
internal object KeywordReplyFaResponse {
    fun audioUrl(status: Int, body: String): String {
        val json = runCatching { JSONObject(body) }.getOrNull()
        val link = json?.optString("url").orEmpty()
        val decoded = runCatching { java.net.URLDecoder.decode(link, "UTF-8") }.getOrDefault(link)
        check(status != 403 && json?.optString("code") != "403" && !decoded.contains("秘钥错误") && !decoded.contains("密钥错误")) {
            "轩心云密钥无效或未配置，请检查密钥与服务权限"
        }
        check(status in 200..299) { "轩心云合成失败，HTTP $status" }
        check(link.startsWith("https://") || link.startsWith("http://")) { "轩心云未返回有效音频地址" }
        return link
    }
}
