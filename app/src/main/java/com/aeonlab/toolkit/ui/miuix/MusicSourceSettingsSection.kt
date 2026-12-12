package com.aeonlab.toolkit.ui.miuix

import android.content.SharedPreferences
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import top.yukonga.miuix.kmp.basic.Text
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
    val scope = rememberCoroutineScope()
    var musicSource by remember { mutableStateOf(sp.getString("music_default_source", "kugou") ?: "kugou") }
    var sourceConfig by remember { mutableStateOf(java.util.Properties().apply {
        sp.all.forEach { (key, value) -> if (key.startsWith("music_") && value != null) setProperty(key, value.toString()) }
    }) }
    fun saveSource(key: String, value: String) {
        sp.edit().putString(key, value).apply()
        sourceConfig = java.util.Properties().apply { putAll(sourceConfig); setProperty(key, value) }
    }
    var sourceOrder by remember { mutableStateOf(MusicSourcePolicy.order(sourceConfig)) }
    var nicknameSuffix by remember { mutableStateOf(sp.getString("music_nickname_suffix", "").orEmpty()) }
    var qqUin by remember { mutableStateOf(sp.getString("music_qq_uin", "").orEmpty()) }
    var nicknameEnabled by remember { mutableStateOf(sp.getBoolean("qq_music_order_replace_singer_with_nickname", false)) }
    var musicApiLink by remember { mutableStateOf(sp.getString("music_api_draft_link", "").orEmpty()) }
    var musicTestKeyword by remember { mutableStateOf(sp.getString("music_api_test_keyword", "").orEmpty()) }
    var musicDetailLink by remember { mutableStateOf(sp.getString("music_api_draft_detail", "").orEmpty()) }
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
        PopupChoiceRow(
            title = "默认音源",
            summary = MusicSourcePolicy.label(sourceConfig, musicSource),
            options = sourceOrder.map { PopupChoice(MusicSourcePolicy.label(sourceConfig, it), it) },
            currentValue = musicSource,
            onValueChanged = {
                musicSource = it
                invalidate()
                sp.edit().putString("music_default_source", it).apply()
            }
        )
        InsetDivider()
        SwitchRow(
            checked = MusicSourcePolicy.enabled(sourceConfig, musicSource),
            title = "启用 ${MusicSourcePolicy.label(sourceConfig, musicSource)}",
            summary = "关闭后所有点歌入口与自动切源均跳过此平台",
            onCheckedChange = { saveSource("music_source_enabled_$musicSource", it.toString()) }
        )
        InsetDivider()
        InputRow("平台显示名称", "仅修改界面名称，平台标识与已保存接口保持关联", sourceConfig.getProperty("music_source_name_$musicSource", "")) {
            saveSource("music_source_name_$musicSource", it)
        }
        InsetDivider()
        InputRow("接口链接", "粘贴带有测试歌名的完整搜索接口链接", musicApiLink, minLines = 2) {
            musicApiLink = it
            invalidate()
            sp.edit().putString("music_api_draft_link", it).apply()
        }
        InsetDivider()
        InputRow("测试歌名", "填写链接里用于搜索的真实歌曲名", musicTestKeyword) {
            musicTestKeyword = it
            invalidate()
            sp.edit().putString("music_api_test_keyword", it).apply()
        }
        if (musicApiAdvanced) {
            InsetDivider()
            InputRow("详情接口（可选）", "仅当搜索结果只有歌曲 ID 时使用；链接中用 {id} 表示歌曲 ID", musicDetailLink, minLines = 2) {
                musicDetailLink = it
                invalidate()
                sp.edit().putString("music_api_draft_detail", it).apply()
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
                                    sp.edit().putString("music_api_draft_link", testedLink)
                                        .putString("music_api_test_keyword", testedKeyword).apply()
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
                    edit.putString("music_default_source", musicSource)
                    pendingMusicDetail?.let { detail ->
                        edit.putString("api_detail_url_$musicSource", musicDetailLink.trim())
                        edit.putString("api_detail_url_path_$musicSource", detail.urlPath)
                        if (detail.lyricPath.isNotBlank()) edit.putString("api_detail_lyric_path_$musicSource", detail.lyricPath)
                    }
                    edit.apply()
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
    SettingsCard {
        SwitchRow(
            checked = sourceConfig.getProperty("music_auto_fallback_enabled", "true") !in listOf("false", "off", "0"),
            title = "自动切换音源",
            summary = "当前平台失效或未搜到歌曲时，按下列顺序尝试已启用平台",
            onCheckedChange = { saveSource("music_auto_fallback_enabled", it.toString()) }
        )
        sourceOrder.forEachIndexed { index, source ->
            InsetDivider()
            PopupChoiceRow(
                title = "${index + 1}. ${MusicSourcePolicy.label(sourceConfig, source)}",
                summary = if (MusicSourcePolicy.enabled(sourceConfig, source)) "已启用 · 点击调整优先级" else "已停用 · 自动切源会跳过",
                options = sourceOrder.indices.map { PopupChoice("第 ${it + 1} 位", it.toString()) },
                currentValue = index.toString(),
                onValueChanged = { value ->
                    val target = value.toIntOrNull()?.coerceIn(0, sourceOrder.lastIndex) ?: index
                    sourceOrder = sourceOrder.toMutableList().apply { remove(source); add(target, source) }
                    saveSource("music_source_priority", sourceOrder.joinToString(","))
                    musicSource = sourceOrder.first()
                    saveSource("music_default_source", musicSource)
                    invalidate()
                }
            )
            SwitchRow(
                checked = MusicSourcePolicy.enabled(sourceConfig, source),
                title = "启用 ${MusicSourcePolicy.label(sourceConfig, source)}",
                summary = "参与点歌搜索和自动切源",
                onCheckedChange = { saveSource("music_source_enabled_$source", it.toString()) }
            )
        }
    }
    SettingsCard {
        SwitchRow(checked = nicknameEnabled, title = "歌手替换为点歌人昵称", summary = "优先使用群昵称，其次备注和昵称",
            onCheckedChange = { nicknameEnabled = it; sp.edit().putBoolean("qq_music_order_replace_singer_with_nickname", it).apply() })
        if (nicknameEnabled) {
            InsetDivider()
            InputRow("昵称歌手后缀", "直接追加在点歌人昵称后；需要间隔时请自行填写空格", nicknameSuffix) {
                nicknameSuffix = it
                saveSource("music_nickname_suffix", it)
            }
        }
        InsetDivider()
        InputRow("QQ 音乐 UIN", "填写用于 QQ 音乐取链的 QQ 号；留空使用原默认值，修改后下次点歌生效", qqUin) { value ->
            if (value.length <= 20 && value.all(Char::isDigit)) {
                qqUin = value
                saveSource("music_qq_uin", value)
            }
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