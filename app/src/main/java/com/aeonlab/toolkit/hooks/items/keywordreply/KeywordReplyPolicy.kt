package com.aeonlab.toolkit.hooks.items.keywordreply

import org.json.JSONObject
import java.util.Properties
import java.util.regex.Pattern

/** 不依赖 Android/反射的旧规则策略，供原生入口及 JVM 回归共同调用。 */
internal object KeywordReplyPolicy {
    data class Input(
        val account: String, val talker: String, val sender: String, val content: String,
        val group: Boolean, val atMe: Boolean, val atAll: Boolean,
        val foreground: Boolean?, val friend: Boolean?, val source: String,
        val minuteOfDay: Int, val dailyCount: Int, val displayName: String = "", val messageId: Long = 0L
    )
    enum class Denied { ACCOUNT, TARGET, MASTER, PERMISSION, FOREGROUND, PC_SOURCE, AT_REQUIRED, NON_FRIEND, TIME, DAILY }

    fun deny(p: Properties, input: Input): Denied? {
        if (input.account.isBlank()) return Denied.ACCOUNT
        if (input.talker.isBlank() || input.sender.isBlank() || input.sender == input.account) return Denied.TARGET
        if (!p.bool("kr_master")) return Denied.MASTER
        if (!allowed(p, input)) return Denied.PERMISSION
        if (p.bool("kr_bg_only") && input.foreground != false) return Denied.FOREGROUND
        if (p.bool("kr_pc_cancel") && pcSource(input.source)) return Denied.PC_SOURCE
        if (input.group && p.bool("kr_group_at_only") && !input.atMe) return Denied.AT_REQUIRED
        if (!input.group && !p.bool("kr_non_friend") && input.friend != true) return Denied.NON_FRIEND
        if (p.bool("kr_time_enable") && !inTimeRange(p.getProperty("kr_time_range", ""), input.minuteOfDay)) return Denied.TIME
        val max = p.getProperty("kr_max_daily", "0").toIntOrNull() ?: 0
        if (p.bool("kr_max_enable") && max > 0 && input.dailyCount >= max) return Denied.DAILY
        return null
    }

    fun matches(rule: JSONObject, content: String, selfNames: List<String> = emptyList()): Boolean {
        if (!rule.optBoolean("enabled", true)) return false
        val keywords = keywords(rule.optString("keyword", ""), rule.optInt("matchType", 0) == 2)
        val plain = stripAtPrefix(content, selfNames)
        val excluded = rule.optString("excludedKeywords", "").split(',').map(String::trim).filter(String::isNotEmpty)
        if (excluded.any { plain.contains(it) }) return false
        when (rule.optInt("matchType", 0)) {
            1 -> return keywords.any { it == plain }
            2 -> return keywords.any { keyword -> runCatching { Regex(keyword).containsMatchIn(plain) }.getOrDefault(false) }
            3 -> return true
        }
        if (keywords.isEmpty()) return false
        if (!rule.optBoolean("legacyWordBoundary", false)) return keywords.any { plain.contains(it) }
        return keywords.any { keyword ->
            val pattern = Pattern.compile("(?<=^|[\\s\\p{P}\\p{S}\\u00A0\\u2005])" + Pattern.quote(keyword) + "(?=$|[\\s\\p{P}\\p{S}\\u00A0\\u2005])")
            pattern.matcher(plain).find()
        }
    }

    /** 正则只在顶层英文逗号处拆分，保留量词、字符组、分组与转义逗号。 */
    internal fun keywords(value: String, regex: Boolean): List<String> {
        if (!regex) return value.split(',').map(String::trim).filter(String::isNotEmpty)
        val result = ArrayList<String>()
        var start = 0; var escaped = false; var square = 0; var brace = 0; var paren = 0
        value.forEachIndexed { index, c ->
            if (escaped) escaped = false
            else when (c) {
                '\\' -> escaped = true
                '[' -> square++
                ']' -> square = (square - 1).coerceAtLeast(0)
                '{' -> if (square == 0) brace++
                '}' -> if (square == 0) brace = (brace - 1).coerceAtLeast(0)
                '(' -> if (square == 0) paren++
                ')' -> if (square == 0) paren = (paren - 1).coerceAtLeast(0)
                ',' -> if (square == 0 && brace == 0 && paren == 0) {
                    result += value.substring(start, index).trim(); start = index + 1
                }
            }
        }
        result += value.substring(start).trim()
        return result.filter(String::isNotEmpty)
    }

    fun stripAtPrefix(content: String, selfNames: List<String>): String {
        var text = content.trim()
        selfNames.filter(String::isNotBlank).forEach { name ->
            text = text.replaceFirst(Regex("^\\s*@\\s*" + Pattern.quote(name.trim()) + "[\\s\\u00A0\\u2005]*"), "").trim()
        }
        if (!text.contains('\u2005')) text = text.replaceFirst(Regex("^@[\\s\\u00A0]+"), "")
        repeat(3) {
            if (text.startsWith("@")) {
                val delimiter = text.indexOf('\u2005')
                text = if (delimiter >= 0) text.substring(delimiter + 1).trim()
                else text.replaceFirst(Regex("^@[^\\s\\u00A0]+[\\s\\u00A0]+"), "").trim()
            }
        }
        return text
    }

    fun inTimeRange(range: String, minute: Int): Boolean {
        if (range.isBlank()) return true
        if (minute !in 0..1439) return false
        val bounds = range.split('-')
        if (bounds.size != 2) return false
        val start = parseMinute(bounds[0]) ?: return false
        val end = parseMinute(bounds[1]) ?: return false
        return if (start <= end) minute in start..end else minute >= start || minute <= end
    }

    fun delayRange(p: Properties): LongRange {
        if (!p.bool("kr_delay_enable")) return 0L..0L
        val parts = p.getProperty("kr_delay_range", "").split('-')
        if (parts.size != 2) return 0L..0L
        val first = parts[0].trim().toLongOrNull()?.coerceIn(0L, 600000L) ?: return 0L..0L
        val last = parts[1].trim().toLongOrNull()?.coerceIn(first, 600000L) ?: return 0L..0L
        return first..last
    }

    private fun allowed(p: Properties, input: Input): Boolean {
        val key = if (input.group) "kr_wl_groups" else "kr_wl_friends"
        val values = p.getProperty(key, "").split(',').map(String::trim).filter(String::isNotEmpty)
        if (values.isEmpty()) return true
        val normalized = input.talker.removeSuffix("@chatroom")
        val hit = values.any {
            it.removeSuffix("@chatroom") == normalized ||
                (input.displayName.isNotBlank() && (input.displayName.contains(it) || it.contains(input.displayName)))
        }
        return if (p.getProperty("kr_wl_mode") == "include") hit else !hit
    }

    private fun parseMinute(value: String): Int? {
        val parts = value.trim().split(':')
        if (parts.size != 2) return null
        val hour = parts[0].toIntOrNull() ?: return null
        val minute = parts[1].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour * 60 + minute
    }

    private fun pcSource(source: String): Boolean {
        val value = source.lowercase(java.util.Locale.ROOT)
        return listOf("pcsource", "pcclient", "pcsrc", "windows", "winphone", "desktop", "macos", "mac os", "macbook", "ipad")
            .any(value::contains) || Regex("(?<![\\p{L}\\p{N}])(pc|mac|win)(?![\\p{L}\\p{N}])").containsMatchIn(value)
    }

    internal fun Properties.bool(key: String, default: Boolean = false): Boolean =
        getProperty(key)?.equals("true", ignoreCase = true) ?: default
}
