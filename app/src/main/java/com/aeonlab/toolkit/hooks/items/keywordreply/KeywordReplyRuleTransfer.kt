package com.aeonlab.toolkit.hooks.items.keywordreply

import org.json.JSONArray
import org.json.JSONObject

/** 规则专用交换格式：不携带机器人密钥、账号权限或统计数据。 */
internal object KeywordReplyRuleTransfer {
    const val MAX_BYTES = 2 * 1024 * 1024
    fun encode(model: KeywordReplySettingsModel, index: Int? = null): String {
        val rules = if (index == null) JSONArray(model.rules.toString()) else JSONArray().put(model.rule(index))
        return JSONObject().put("format", "aeonlab.keyword.rules").put("version", 1).put("rules", rules).toString(2)
            .also { require(it.toByteArray(Charsets.UTF_8).size <= MAX_BYTES) { "导出规则超过 2 MiB" } }
    }
    fun decode(text: String): List<JSONObject> {
        require(text.toByteArray(Charsets.UTF_8).size <= MAX_BYTES) { "规则文件超过 2 MiB" }
        val clean = text.trim().removePrefix("\uFEFF").trim()
        val array = if (clean.startsWith("[")) JSONArray(clean) else JSONObject(clean).let {
            require(it.optString("format") == "aeonlab.keyword.rules" && it.optInt("version") == 1) { "不是受支持的规则文件" }
            it.getJSONArray("rules")
        }
        require(array.length() in 1..1000) { "每次导入须包含 1 至 1000 条规则" }
        return (0 until array.length()).map { i ->
            val rule = JSONObject(array.getJSONObject(i).toString())
            require(rule.get("name") is String && rule.get("keyword") is String) { "第 ${i + 1} 条规则缺少名称或关键词" }
            require(rule.getInt("matchType") in 0..3) { "规则匹配方式无效" }
            require(rule.optLong("cooldownSeconds", 0) in 0..Long.MAX_VALUE / 1000) { "规则冷却时间无效" }
            if (rule.optInt("matchType") == 2) KeywordReplyPolicy.keywords(rule.getString("keyword"), true).forEach { Regex(it) }
            val steps = rule.getJSONArray("steps")
            require(steps.length() <= 1000) { "回复步骤过多" }
            for (j in 0 until steps.length()) {
                val step = steps.getJSONObject(j)
                require(step.getString("legacyType") in KeywordReplySettingsModel.TYPES) { "不支持的回复类型" }
                require(step.get("content") is String) { "回复内容格式错误" }
                require(step.optLong("delayMs", 0) in 0..600000) { "步骤延迟无效" }
            }
            rule
        }
    }
    fun append(model: KeywordReplySettingsModel, text: String): Int {
        val incoming = decode(text)
        require(model.ruleCount() + incoming.size <= 1000) { "规则总数不能超过 1000 条" }
        // 在独立草稿中完成全部校验和标识重建后才替换，失败不留下半条规则。
        val draft = KeywordReplySettingsModel(model.toJson())
        for (source in incoming) {
            val index = draft.addRule()
            val target = draft.rule(index)
            val id = target.getString("id")
            source.keys().forEach { key -> if (key != "id" && key != "steps") target.put(key, source.get(key)) }
            val steps = JSONArray()
            val original = source.getJSONArray("steps")
            for (j in 0 until original.length()) {
                val step = JSONObject(original.getJSONObject(j).toString()).put("id", "${id}_${j + 1}")
                steps.put(step)
            }
            target.put("steps", steps)
            for (j in 0 until steps.length()) draft.setStepType(index, j, steps.getJSONObject(j).getString("legacyType"))
        }
        model.snapshot.put("rules", JSONArray(draft.rules.toString()))
        return incoming.size
    }
}
