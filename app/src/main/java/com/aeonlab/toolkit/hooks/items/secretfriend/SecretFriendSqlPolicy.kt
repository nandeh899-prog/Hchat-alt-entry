package com.aeonlab.toolkit.hooks.items.secretfriend

/** 纯 SQL 注入逻辑，独立于 Xposed Hook，便于单元测试。 */
internal object SecretFriendSqlPolicy {
    /** Nested SELECTs, quoted strings and comments must not select a surface rule. */
    fun outerFromTable(sql: String): String? {
        val tokenPattern = Regex(
            """' (?: '' | [^'] )* ' | -- [^\r\n]* | /\* [\s\S]*? \*/ | "(?: "" | [^"] )*" | `[^`]*` | \[[^\]]*\] | [()] | [A-Za-z_][A-Za-z_0-9]* | \S""",
            RegexOption.COMMENTS
        )
        var depth = 0
        var expectingTable = false
        for (match in tokenPattern.findAll(sql)) {
            val token = match.value
            if (token.startsWith("--") || token.startsWith("/*")) continue
            if (depth == 0 && expectingTable) {
                if (token == "(" || token.startsWith("'")) return null
                if (sql.substring(match.range.last + 1).trimStart().startsWith(".")) return null
                return token.removeSurrounding("\"").removeSurrounding("`")
                    .removeSurrounding("[", "]").lowercase()
            }
            when (token) {
                "(" -> depth++
                ")" -> { depth--; if (depth < 0) return null }
                else -> if (depth == 0 && token.equals("FROM", true)) expectingTable = true
            }
        }
        return null
    }

    fun injectCondition(sql: String, condition: String): String? {
        val semi = sql.trimEnd().endsWith(";")
        val body = if (semi) sql.trimEnd().removeSuffix(";") else sql
        val insertionPoint = listOf(" order by ", " group by ", " limit ")
            .map { body.indexOf(it, ignoreCase = true) }
            .filter { it >= 0 }
            .minOrNull() ?: body.length
        val head = body.substring(0, insertionPoint)
        val tail = body.substring(insertionPoint)
        if (Regex("\\bor\\s+[\\w.]*\\s*=\\s*'[^']*'\\s*$", RegexOption.IGNORE_CASE).containsMatchIn(head)) {
            return null
        }
        val connector = if (head.contains(" where ", ignoreCase = true)) " AND " else " WHERE "
        return head + connector + condition + tail + if (semi) ";" else ""
    }
}
