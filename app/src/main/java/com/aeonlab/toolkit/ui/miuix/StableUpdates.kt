package com.aeonlab.toolkit.ui.miuix

import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection

internal object StableUpdates {
    const val REPO = "https://github.com/nandeh899-prog/Hchat-alt-entry"
    private const val MANIFEST = "https://raw.githubusercontent.com/nandeh899-prog/Hchat-alt-entry/updates-stable/updates/stable.json"
    fun history(): List<JSONObject> {
        val connection = URL(MANIFEST).openConnection() as HttpsURLConnection
        val raw = try {
            connection.connectTimeout = 5000
            connection.readTimeout = 8000
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            check(connection.responseCode == 200) { "稳定版本清单暂不可用" }
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val buffer = CharArray(4096)
                buildString {
                    while (true) {
                        val count = reader.read(buffer)
                        if (count < 0) break
                        require(length + count <= 262144) { "版本清单过大" }
                        append(buffer, 0, count)
                    }
                }
            }
        } finally { connection.disconnect() }
        val root = JSONObject(raw)
        require(root.getString("channel") == "stable")
        val versions = root.getJSONArray("versions")
        require(versions.length() in 1..200)
        return (0 until versions.length()).map { index ->
            val item = versions.getJSONObject(index)
            val run = item.getLong("runId")
            require(run > 0 && item.getInt("versionCode") > 0 && item.getString("versionName").isNotBlank())
            val name = item.getString("versionName")
            item.put("apkUrl", "$REPO/releases/download/v$name/Toolbox-theme-" + item.getInt("versionCode") + ".apk")
        }.distinctBy { it.getInt("versionCode") }.sortedByDescending { it.getInt("versionCode") }
    }
}
