package com.aeonlab.toolkit.ui.miuix

import android.content.SharedPreferences
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import androidx.compose.runtime.key
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aeonlab.toolkit.hooks.items.musicorder.MusicApiDiscovery
import com.aeonlab.toolkit.hooks.items.musicorder.MusicSourcePolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.net.URL

/**
 * 音源与接口：自动识别接口参数与返回字段，预览接口真实返回，只有用户显式保存才写入配置。
 * 单独成文件，避免 MiuixSettingsPageKt 超过 JVM 单类 64KB 上限。
 */
@Composable
internal fun MusicSourceSettingsSection(sp: SharedPreferences) {
    fun snapshot() = java.util.Properties().apply {
        sp.all.forEach { (k, v) -> if (v != null && (k.startsWith("music_") || k.startsWith("api_"))) setProperty(k, v.toString()) }
    }
    var config by remember { mutableStateOf(snapshot()) }
    var selected by remember { mutableStateOf<String?>(null) }
    var newName by remember { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    fun refresh() { config = snapshot() }
    fun save(k: String, v: String) {
        val edit = sp.edit().putString(k, v)
        if (!sp.contains("music_source_priority")) edit.putString("music_source_priority", MusicSourcePolicy.order(config).joinToString(",")).remove("music_default_source")
        edit.apply(); refresh()
    }
    val order = MusicSourcePolicy.order(config)
    SmallTitle(text = "音源优先级")
    SettingsCard {
        InfoRow("首选音源", MusicSourcePolicy.preferred(config).let { if (it.isBlank()) "无已启用平台" else MusicSourcePolicy.label(config, it) })
        InsetDivider()
        SwitchRow(checked = config.getProperty("music_auto_fallback_enabled", "true") !in listOf("false", "off", "0"),
            title = "自动切换音源", summary = "从首个已启用平台开始；失败后按优先级继续，成功即停止",
            onCheckedChange = { save("music_auto_fallback_enabled", it.toString()) })
        order.forEachIndexed { index, source ->
            InsetDivider()
            PopupChoiceRow(title = "${index + 1}. ${MusicSourcePolicy.label(config, source)}",
                summary = if (MusicSourcePolicy.enabled(config, source)) "已启用 · 调整优先级" else "已停用 · 搜索时跳过",
                options = order.indices.map { PopupChoice("第 ${it + 1} 位", it.toString()) }, currentValue = index.toString(),
                onValueChanged = { value ->
                    val target = value.toIntOrNull()?.coerceIn(0, order.lastIndex) ?: index
                    val next = order.toMutableList().apply { remove(source); add(target, source) }
                    sp.edit().putString("music_source_priority", next.joinToString(",")).remove("music_default_source").apply()
                    refresh()
                })
        }
    }
    SmallTitle(text = "音乐平台")
    SettingsCard {
        order.forEachIndexed { index, source ->
            if (index > 0) InsetDivider()
            ActionRow(MusicSourcePolicy.label(config, source),
                if (selected == source) "收起平台设置" else "启停 · 替换接口 · 自定义名 · 恢复默认") {
                selected = if (selected == source) null else source
            }
            if (selected == source) key(source) {
                SwitchRow(checked = MusicSourcePolicy.enabled(config, source), title = "启用此平台",
                    summary = "所有点歌入口共用此开关", onCheckedChange = { save("music_source_enabled_$source", it.toString()) })
                InputRow("自定义名称", "留空显示内置名称", config.getProperty("music_source_name_$source", "")) {
                    save("music_source_name_$source", it)
                }
                if (source == "qq") {
                    InputRow("QQ 音乐 UIN", "用于 QQ 音乐取链的 QQ 号，留空使用默认值", config.getProperty("music_qq_uin", "")) {
                        if (it.length <= 20 && it.all(Char::isDigit)) save("music_qq_uin", it)
                    }
                    InfoRow("默认接口", "统一 QQ 音乐源，与原 QQ 点歌共用")
                }
                var replacing by remember { mutableStateOf(false) }
                var restoreConfirm by remember { mutableStateOf(false) }
                var deleteConfirm by remember { mutableStateOf(false) }
                ActionRow("替换接口", if (replacing) "收起接口编辑" else if (sp.getString("api_url_$source", "").isNullOrBlank())
                    (if (source in MusicSourcePolicy.sources) "使用内置接口" else "尚未配置接口") else "已保存自定义接口") { replacing = !replacing }
                if (replacing) MusicPlatformApiEditor(sp, source, onSaved = { refresh() })
                ActionRow("恢复默认", if (restoreConfirm) "再次点击确认；清除自定义接口和名称" else
                    if (source in MusicSourcePolicy.sources) "恢复内置接口与名称，保留启停和优先级" else "清空接口和名称，保留此平台") {
                    if (!restoreConfirm) restoreConfirm = true else {
                        val edit = sp.edit()
                        snapshot().stringPropertyNames().filter { (it.startsWith("api_") || it.startsWith("music_api_")) && it.endsWith("_$source") || it == "music_source_name_$source" }.forEach(edit::remove)
                        edit.putString("music_source_api_default_$source", "true").apply()
                        replacing = false; restoreConfirm = false; refresh()
                    }
                }
                if (source in MusicSourcePolicy.customSources(config)) {
                    ActionRow("删除此音乐源", if (deleteConfirm) "再次点击确认删除此平台及其配置" else "仅自定义平台支持删除") {
                        if (!deleteConfirm) deleteConfirm = true else {
                            val next = MusicSourcePolicy.removeCustom(snapshot(), source)
                            val edit = sp.edit()
                            MusicSourcePolicy.sourceKeys(snapshot(), source).forEach(edit::remove)
                            edit.remove("music_source_api_default_$source")
                            edit.putString("music_custom_sources", next.getProperty("music_custom_sources", ""))
                                .putString("music_source_priority", next.getProperty("music_source_priority", ""))
                                .remove("music_default_source").apply()
                            selected = null; refresh()
                        }
                    }
                }
            }
        }
        InsetDivider()
        ActionRow("新建音乐源", "新增内置平台以外的音乐平台") { creating = !creating }
        if (creating) {
            InputRow("新平台名称", "填写便于识别的名称", newName) { newName = it.take(80) }
            TextButton(text = "创建音乐平台", enabled = newName.isNotBlank(), onClick = {
                val source = "custom_" + java.util.UUID.randomUUID().toString().replace("-", "")
                sp.edit().putString("music_custom_sources", (MusicSourcePolicy.customSources(config) + source).joinToString(","))
                    .putString("music_source_name_$source", newName.trim())
                    .putString("music_source_enabled_$source", "false")
                    .putString("music_source_priority", (order + source).joinToString(",")).remove("music_default_source").apply()
                newName = ""; creating = false; selected = source; refresh()
            })
        }
    }
}
@Composable
private fun MusicPlatformApiEditor(sp: SharedPreferences, musicSource: String, onSaved: () -> Unit) {
    val scope = rememberCoroutineScope()
    var musicApiLink by remember { mutableStateOf(sp.getString("music_api_draft_link_$musicSource", "").orEmpty()) }
    var musicTestKeyword by remember { mutableStateOf(sp.getString("music_api_test_keyword_$musicSource", "").orEmpty()) }
    var musicDetailLink by remember { mutableStateOf(sp.getString("music_api_draft_detail_$musicSource", "").orEmpty()) }
    var musicApiBusy by remember { mutableStateOf(false) }
    var musicApiMessage by remember { mutableStateOf("") }
    var musicApiPreview by remember { mutableStateOf("") }
    var musicApiAdvanced by remember { mutableStateOf(false) }
    var pendingMusicConfig by remember { mutableStateOf<java.util.Properties?>(null) }
    var pendingMusicDetail by remember { mutableStateOf<MusicApiDiscovery.DetailResult?>(null) }

    // 任何输入变化都作废上一次识别结果，避免把旧结果保存到新音源。
    fun invalidate() {
        pendingMusicConfig = null
        pendingMusicDetail = null
        musicApiPreview = ""
        musicApiMessage = ""
    }

    SettingsCard {
        InputRow("接口链接", "粘贴带有测试歌名的完整搜索接口链接", musicApiLink, minLines = 2) {
            musicApiLink = it
            invalidate()
            sp.edit().putString("music_api_draft_link_$musicSource", it).apply()
        }
        InsetDivider()
        InputRow("测试歌名", "填写链接里用于搜索的真实歌曲名", musicTestKeyword) {
            musicTestKeyword = it
            invalidate()
            sp.edit().putString("music_api_test_keyword_$musicSource", it).apply()
        }
        if (musicApiAdvanced) {
            InsetDivider()
            InputRow("详情接口（可选）", "仅当搜索结果只有歌曲 ID 时使用；链接中用 {id} 表示歌曲 ID", musicDetailLink, minLines = 2) {
                musicDetailLink = it
                invalidate()
                sp.edit().putString("music_api_draft_detail_$musicSource", it).apply()
            }
        }
        InsetDivider()
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(
                text = if (musicApiBusy) "测试中…" else "自动识别并测试",
                enabled = !musicApiBusy,
                onClick = {
                    if (musicTestKeyword.isBlank() || musicApiLink.isBlank()) {
                        musicApiMessage = "请先填写接口链接和测试歌名"
                    } else {
                        val testedSource = musicSource
                        val testedLink = musicApiLink
                        val testedKeyword = musicTestKeyword
                        val testedDetail = musicDetailLink
                        invalidate()
                        musicApiBusy = true
                        musicApiMessage = "正在请求接口；此处只检查返回内容，不会发送歌曲"
                        scope.launch {
                            val tested = withContext(Dispatchers.IO) {
                                runCatching {
                                    val template = MusicApiDiscovery.template(testedLink, testedKeyword)
                                    fun request(url: String): String {
                                        val connection = URL(url).openConnection() as java.net.HttpURLConnection
                                        connection.connectTimeout = 8000
                                        connection.readTimeout = 8000
                                        connection.instanceFollowRedirects = true
                                        return try {
                                            val ok = connection.responseCode in 200..299
                                            val stream = (if (ok) connection.inputStream else connection.errorStream)
                                                ?: error("HTTP ${connection.responseCode}")
                                            stream.bufferedReader(Charsets.UTF_8).use { reader ->
                                                val body = buildString {
                                                    val buffer = CharArray(8192)
                                                    while (true) {
                                                        val count = reader.read(buffer)
                                                        if (count < 0) break
                                                        require(length + count <= 2_000_000) { "接口返回过大" }
                                                        append(buffer, 0, count)
                                                    }
                                                }
                                                require(ok) { "接口请求失败：HTTP ${connection.responseCode}" }
                                                body
                                            }
                                        } finally {
                                            connection.disconnect()
                                        }
                                    }
                                    val body = request(template.replace("{keyword}", MusicApiDiscovery.encode(testedKeyword.trim())))
                                    val result = MusicApiDiscovery.inspect(body, testedKeyword.trim())
                                    var detailResult: MusicApiDiscovery.DetailResult? = null
                                    if (result.usable && result.audio.isBlank()) {
                                        require(result.identifier.isNotBlank()) { "搜索结果没有播放地址或歌曲 ID" }
                                        require(testedDetail.isNotBlank()) { "搜索结果只有歌曲 ID；请展开高级选项填写详情接口" }
                                        require(testedDetail.contains("{id}")) { "详情接口链接需要包含 {id} 占位符" }
                                        detailResult = MusicApiDiscovery.inspectDetail(
                                            request(testedDetail.replace("{id}", MusicApiDiscovery.encode(result.identifier)))
                                        )
                                        require(detailResult.usable) { detailResult.error }
                                    }
                                    require(result.usable) { result.error }
                                    Triple(template, result, detailResult)
                                }
                            }
                            if (musicSource != testedSource || musicApiLink != testedLink ||
                                musicTestKeyword != testedKeyword || musicDetailLink != testedDetail
                            ) {
                                musicApiBusy = false
                                musicApiMessage = "输入已变化，请重新测试后保存"
                                return@launch
                            }
                            tested.fold(
                                onSuccess = { (template, result, detail) ->
                                    val config = MusicApiDiscovery.configuration(testedSource, template, result)
                                    sp.edit().putString("music_api_draft_link_$musicSource", testedLink)
                                        .putString("music_api_test_keyword_$musicSource", testedKeyword).apply()
                                    musicApiPreview = buildString {
                                        append("返回歌曲：${result.title}")
                                        if (result.singer.isNotBlank()) append(" · ${result.singer}")
                                        append("\n播放地址：已识别")
                                        if (detail != null) {
                                            append("\n详情接口：已识别播放地址")
                                            if (detail.lyricPath.isNotBlank()) append("和歌词")
                                        }
                                    }
                                    musicApiMessage = "测试通过。确认预览无误后点保存。"
                                    // 只保留内存候选，未点保存绝不落盘。
                                    pendingMusicConfig = config
                                    pendingMusicDetail = detail
                                },
                                onFailure = {
                                    musicApiPreview = ""
                                    musicApiMessage = it.message ?: "接口识别失败，请检查链接和返回内容"
                                }
                            )
                            musicApiBusy = false
                        }
                    }
                }
            )
            TextButton(
                text = "保存接口",
                enabled = !musicApiBusy && pendingMusicConfig != null,
                onClick = {
                    val candidate = pendingMusicConfig ?: return@TextButton
                    val edit = sp.edit()
                    sp.all.keys.filter { key -> key.startsWith("api_") && key.endsWith("_$musicSource") }
                        .forEach(edit::remove)
                    candidate.stringPropertyNames().forEach { key -> edit.putString(key, candidate.getProperty(key)) }
                    if (pendingMusicDetail != null) edit.putString("api_type_$musicSource", "二段式聚合详情型")
                    edit.putString("music_source_api_default_$musicSource", "false")
                    pendingMusicDetail?.let { detail ->
                        edit.putString("api_detail_url_$musicSource", musicDetailLink.trim())
                        edit.putString("api_detail_url_path_$musicSource", detail.urlPath)
                        if (detail.lyricPath.isNotBlank()) edit.putString("api_detail_lyric_path_$musicSource", detail.lyricPath)
                    }
                    edit.apply()
                    onSaved()
                    musicApiMessage = "已保存。小智、关键词 AI 与点歌服务会使用该音源配置。"
                    pendingMusicConfig = null
                },
                colors = ButtonDefaults.textButtonColorsPrimary()
            )
        }
        TextButton(text = if (musicApiAdvanced) "收起高级选项" else "高级选项", onClick = { musicApiAdvanced = !musicApiAdvanced })
        if (musicApiPreview.isNotBlank()) {
            InsetDivider()
            MusicSourcePreview(musicApiPreview)
        }
        if (musicApiMessage.isNotBlank()) {
            Text(
                musicApiMessage,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                fontSize = 12.sp
            )
        }
    }
}
@Composable
internal fun MusicNicknameSettingsRows(sp: SharedPreferences) {
    var enabled by remember { mutableStateOf(sp.getBoolean("qq_music_order_replace_singer_with_nickname", false)) }
    var suffix by remember { mutableStateOf(sp.getString("music_nickname_suffix", "").orEmpty()) }
    SwitchRow(checked = enabled, title = "歌手替换为点歌人昵称", summary = "优先群昵称，其次备注和昵称",
        onCheckedChange = { enabled = it; sp.edit().putBoolean("qq_music_order_replace_singer_with_nickname", it).apply() })
    if (enabled) {
        InsetDivider()
        InputRow("昵称歌手后缀", "直接追加在昵称后；需要间隔时自行填写空格", suffix) {
            suffix = it; sp.edit().putString("music_nickname_suffix", it).apply()
        }
    }
}
@Composable
private fun MusicSourcePreview(value: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(text = "识别预览", color = MiuixTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
        Text(text = value, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 12.sp)
    }
}