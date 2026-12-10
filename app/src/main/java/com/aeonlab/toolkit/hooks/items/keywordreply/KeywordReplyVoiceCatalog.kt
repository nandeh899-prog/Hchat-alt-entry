package com.aeonlab.toolkit.hooks.items.keywordreply

import org.json.JSONArray
import java.util.Locale

internal object KeywordReplyVoiceCatalog {
    data class Voice(val id: String, val name: String)
    private val chineseNames = mapOf(
        "Xiaoxiao" to "晓晓", "Xiaoyi" to "晓伊", "Yunjian" to "云健", "Yunxi" to "云希",
        "Yunxia" to "云夏", "Yunyang" to "云扬", "Xiaobei" to "晓北", "Xiaoni" to "晓妮",
        "HiuGaai" to "晓佳", "HiuMaan" to "晓曼", "WanLung" to "云龙",
        "HsiaoChen" to "晓臻", "YunJhe" to "云哲", "HsiaoYu" to "晓雨")
    fun microsoftName(id: String, locale: String, gender: String): String {
        val short = id.substringAfterLast('-').removeSuffix("Neural")
        val name = chineseNames[short] ?: short
        val region = when {
            id.contains("liaoning") -> "东北话"
            id.contains("shaanxi") -> "陕西话"
            locale == "zh-CN" -> "普通话"
            locale == "zh-HK" -> "粤语"
            locale == "zh-TW" -> "台湾国语"
            else -> Locale.forLanguageTag(locale).getDisplayName(Locale.SIMPLIFIED_CHINESE).ifBlank { locale }
        }
        val sex = when (gender) { "Female" -> "女声"; "Male" -> "男声"; else -> "" }
        return "$name（$region$sex）"
    }
    fun parseMicrosoft(text: String): List<Voice> {
        val array = JSONArray(text)
        return (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val id = item.optString("ShortName").trim()
            if (id.isBlank()) null else Voice(id, microsoftName(id, item.optString("Locale"), item.optString("Gender")))
        }.distinctBy { it.id }
    }
    fun parseFa(text: String): List<Voice> = text.lineSequence().mapNotNull { line ->
        val match = Regex("^\\s*(\\d+)\\.\\s*(.+?)\\s*$").matchEntire(line) ?: return@mapNotNull null
        val name = match.groupValues[2].trim()
        if (name.isBlank()) null else Voice(match.groupValues[1], name)
    }.distinctBy { it.id }.toList()
    fun field(engine: String): String = when (engine) {
        "wusheng" -> "rai_tts_ws_vid"
        "fa" -> "rai_tts_fa_vid"
        "ms" -> "rai_tts_ms_vid"
        else -> "rai_tts_online_voice"
    }
}
