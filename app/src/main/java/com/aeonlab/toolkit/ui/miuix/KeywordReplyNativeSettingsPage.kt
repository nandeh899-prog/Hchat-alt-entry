package com.aeonlab.toolkit.ui.miuix

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.isActive
import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.Image
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.TextStyle
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import com.aeonlab.toolkit.hooks.items.keywordreply.KeywordReplyNativeSettings
import com.aeonlab.toolkit.hooks.items.keywordreply.KeywordReplySettingsModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class KeywordConfigRoute(val depth: Int) {
    MAIN(0), RULE(1), TRANSFER(1), SINGLE_TRANSFER(2), BOT(0), STEP(2), CATEGORY(1), VOICES(2), PROFILES(1), PROFILE(2), CONTACTS(3), FAVORITE(3), FILE(3), EMOJI(3)
}

/** 草稿与持久化分离。IO 生命周期绑定页面；保存期间的新编辑不会被旧保存结果覆盖。 */
@Composable
internal fun KeywordReplyNativeSettingsPage(
    context: Context, onBack: () -> Unit, onSaved: () -> Unit = {}, startWithBot: Boolean = false
) {
    val host = remember(context) { context.applicationContext ?: context }
    val scope = rememberCoroutineScope()
    var model by remember { mutableStateOf<KeywordReplySettingsModel?>(null) }
    var revision by remember { mutableStateOf(0L) }
    var editGeneration by remember { mutableStateOf(0L) }
    var status by remember { mutableStateOf("正在载入配置") }
    var busy by remember { mutableStateOf(false) }
    var route by remember { mutableStateOf(if (startWithBot) KeywordConfigRoute.BOT else KeywordConfigRoute.MAIN) }
    var pickerBack by remember { mutableStateOf(KeywordConfigRoute.MAIN) }
    var ruleIndex by remember { mutableStateOf(0) }
    var transferIndex by remember { mutableStateOf<Int?>(null) }
    var stepIndex by remember { mutableStateOf(0) }
    var pickField by remember { mutableStateOf("") }
    var profileName by remember { mutableStateOf("") }
    val mainList = rememberLazyListState()
    val botList = rememberLazyListState()
    val categoryList = rememberLazyListState()
    var voiceEngine by remember { mutableStateOf("online") }
    var category by remember { mutableStateOf("music") }
    val changed: () -> Unit = {
        model = model?.let { KeywordReplySettingsModel(it.toJson()) }
        editGeneration++
        status = "有未保存的修改"
    }
    LaunchedEffect(host) {
        val result = withContext(Dispatchers.IO) { KeywordReplyNativeSettings.load(host) }
        result.fold({ document ->
            revision = document.revision
            model = KeywordReplySettingsModel(document.snapshot)
            status = ""
        }, { status = "载入失败：${it.message}" })
    }
    val save: () -> Unit = {
        val snapshot = model?.toJson()
        if (!busy && snapshot != null) {
            busy = true
            val expected = revision
            val generation = editGeneration
            scope.launch {
                try {
                    val result = withContext(Dispatchers.IO) { KeywordReplyNativeSettings.save(host, expected, snapshot) }
                    result.fold({ document ->
                        revision = document.revision
                        val current = generation == editGeneration
                        status = if (current) "配置已保存" else "已保存先前版本，仍有新修改待保存"
                        android.widget.Toast.makeText(context, status, android.widget.Toast.LENGTH_SHORT).show()
                        if (current) onSaved()
                    }, { error ->
                        status = "保存失败：${error.message}"
                        android.widget.Toast.makeText(context, status, android.widget.Toast.LENGTH_LONG).show()
                    })
                } finally { busy = false }
            }
        }
    }
    val draft = model
    if (draft == null) {
        KeywordReplyConfigLoadingPage(status, onBack)
        return
    }
    SettingsRouteTransition(route, label = "KeywordReplyConfig", depthOf = { it.depth }) { current ->
        when (current) {
            KeywordConfigRoute.MAIN -> KeywordReplyConfigMainPage(draft, mainList, status, busy,
                changed, save, onBack, { ruleIndex = it; route = KeywordConfigRoute.RULE },
                { transferIndex = null; route = KeywordConfigRoute.TRANSFER },
                { field ->
                    pickField = field; pickerBack = KeywordConfigRoute.MAIN; route = KeywordConfigRoute.CONTACTS
                })
            KeywordConfigRoute.TRANSFER, KeywordConfigRoute.SINGLE_TRANSFER -> KeywordReplyRuleTransferPage(draft, transferIndex, changed) { route = if (transferIndex == null) KeywordConfigRoute.MAIN else KeywordConfigRoute.RULE }
            KeywordConfigRoute.RULE -> KeywordReplyRuleEditorPage(draft, ruleIndex, changed,
                { route = KeywordConfigRoute.MAIN }, { stepIndex = it; route = KeywordConfigRoute.STEP }, {
                    draft.removeRule(ruleIndex); changed(); route = KeywordConfigRoute.MAIN
                }, { transferIndex = ruleIndex; route = KeywordConfigRoute.SINGLE_TRANSFER })
            KeywordConfigRoute.STEP -> KeywordReplyStepEditorPage(draft, ruleIndex, stepIndex, changed,
                { route = KeywordConfigRoute.RULE }, {
                    draft.removeStep(ruleIndex, stepIndex); changed(); route = KeywordConfigRoute.RULE
                }, { type ->
                    pickField = type
                    pickerBack = KeywordConfigRoute.STEP
                    route = when (type) {
                        "card", "groupCard" -> KeywordConfigRoute.CONTACTS
                        "favorite" -> KeywordConfigRoute.FAVORITE
                        "netGif" -> KeywordConfigRoute.EMOJI
                        else -> KeywordConfigRoute.FILE
                    }
                })
            KeywordConfigRoute.BOT -> KeywordReplyBotEditorPage(draft, changed,
                { onBack() }, { route = KeywordConfigRoute.PROFILES },
                { category = it; route = KeywordConfigRoute.CATEGORY }, botList, save, busy)
            KeywordConfigRoute.CATEGORY -> KeywordReplyBotCategoryPage(draft, category, changed, { route = KeywordConfigRoute.BOT },
                { voiceEngine = it; route = KeywordConfigRoute.VOICES }, categoryList)
            KeywordConfigRoute.VOICES -> KeywordReplyVoicePickerPage(draft, voiceEngine, changed, { route = KeywordConfigRoute.CATEGORY })
            KeywordConfigRoute.PROFILES -> KeywordReplyProfileListPage(draft,
                { profileName = it; route = KeywordConfigRoute.PROFILE }, {
                    profileName = draft.addAiProfile(); changed(); route = KeywordConfigRoute.PROFILE
                }, { route = KeywordConfigRoute.BOT })
            KeywordConfigRoute.PROFILE -> KeywordReplyAiProfilePage(draft, profileName, changed,
                { route = KeywordConfigRoute.PROFILES }, {
                    runCatching { draft.removeAiProfile(profileName) }.fold({
                        changed(); route = KeywordConfigRoute.PROFILES
                    }, {
                        android.widget.Toast.makeText(context, it.message, android.widget.Toast.LENGTH_LONG).show()
                    })
                })
            KeywordConfigRoute.CONTACTS -> KeywordReplyContactPicker(context,
                title = when (pickField) {
                    "card" -> "选择名片联系人"
                    "groupCard" -> "选择邀请群聊"
                    "kr_wl_groups" -> "选择群聊名单"
                    else -> "选择好友名单"
                }, groups = pickField == "groupCard" || pickField == "kr_wl_groups",
                multiple = pickerBack == KeywordConfigRoute.MAIN,
                value = if (pickerBack == KeywordConfigRoute.MAIN) draft.rawString(pickField)
                    else draft.step(ruleIndex, stepIndex).optString("content"),
                onBack = { route = pickerBack }, onPicked = {
                    if (pickerBack == KeywordConfigRoute.MAIN) draft.setRaw(pickField, it)
                    else draft.setStepContent(ruleIndex, stepIndex, it)
                    changed()
                    android.widget.Toast.makeText(context, "已确认选择，返回主页面保存配置后生效", android.widget.Toast.LENGTH_SHORT).show()
                })
            KeywordConfigRoute.EMOJI -> ScheduledEmojiSearchDialog(
                onDismiss = { route = pickerBack }, onSelected = {
                    draft.setStepContent(ruleIndex, stepIndex, it); changed()
                    route = pickerBack
                    android.widget.Toast.makeText(context, "已选择网络表情，保存配置后生效", android.widget.Toast.LENGTH_SHORT).show()
                })
            KeywordConfigRoute.FAVORITE -> KeywordReplyFavoritePicker(
                draft.step(ruleIndex, stepIndex).optString("content"), { route = pickerBack }, {
                    draft.setStepContent(ruleIndex, stepIndex, it); changed()
                })
            KeywordConfigRoute.FILE -> KeywordReplyFilePickerPage(context, { route = pickerBack }, {
                draft.setStepContent(ruleIndex, stepIndex, it); changed()
            })
        }
    }
}


@Composable
internal fun ScheduledEmojiSearchDialog(onDismiss: () -> Unit, onSelected: (String) -> Unit) {
    var keyword by remember { mutableStateOf("") }
    var request by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var retry by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<com.aeonlab.toolkit.hooks.items.scheduledtask.ScheduledEmojiResult>>(emptyList()) }
    var hasNext by remember { mutableStateOf(false) }
    var selectedUrl by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(request, retry) {
        val current = request ?: return@LaunchedEffect
        loading = true
        results = emptyList()
        selectedUrl = null
        error = ""
        hasNext = false
        try {
            val page = withContext(Dispatchers.IO) {
                com.aeonlab.toolkit.hooks.items.scheduledtask.ScheduledEmojiSource.search(current.first, current.second) { !isActive }
            }
            results = page.items
            hasNext = page.hasNext
            if (page.items.isEmpty()) error = "没有找到表情，请换关键词"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = "搜索失败：${e.message ?: "网络异常"}"
        } finally {
            loading = false
        }
    }
    WindowDialog(
        show = true, title = "搜索表情 · 斗图啦", onDismissRequest = onDismiss,
        content = {
            Column(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Text("关键词", color = MiuixTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium)
                    Text("输入 1—40 字，例如：开心", color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 12.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BasicTextField(
                            value = keyword, onValueChange = { keyword = it.take(40) }, singleLine = true,
                            textStyle = TextStyle(color = MiuixTheme.colorScheme.onSurface, fontSize = 14.sp),
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                                .background(MiuixTheme.colorScheme.secondaryVariant)
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        )
                        TextButton(text = if (loading) "重新搜索" else "搜索", onClick = {
                            if (keyword.isNotBlank()) { request = keyword.trim() to 1; retry++ }
                        })
                    }
                }
                if (loading) Text("正在搜索…")
                if (error.isNotBlank()) {
                    Text(error)
                    TextButton(text = "重试", onClick = { retry++ })
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    gridItems(results, key = { it.url }) { result ->
                        ScheduledEmojiPreviewCell(result.title, result.url, selectedUrl == result.url) { selectedUrl = result.url }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!loading && (request?.second ?: 1) > 1) {
                        TextButton(text = "上一页", onClick = {
                            request = request?.let { it.first to (it.second - 1) }
                        }, modifier = Modifier.weight(1f))
                    }
                    if (!loading && hasNext) {
                        TextButton(text = "下一页", onClick = {
                            request = request?.let { it.first to (it.second + 1) }
                        }, modifier = Modifier.weight(1f))
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(text = "取消", onClick = onDismiss, modifier = Modifier.weight(1f))
                    TextButton(text = "选择", enabled = !loading && selectedUrl != null,
                        onClick = { selectedUrl?.let(onSelected) }, modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.textButtonColorsPrimary())
                }
            }
        }
    )
}


@Composable
private fun ScheduledEmojiPreviewCell(title: String, url: String, selected: Boolean, onSelected: () -> Unit) {
    var bitmap by remember(url) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    var failed by remember(url) { mutableStateOf(false) }
    LaunchedEffect(url) {
        try {
            bitmap = withContext(Dispatchers.IO) {
                val bytes = com.aeonlab.toolkit.hooks.items.scheduledtask.ScheduledEmojiSource.thumbnail(url) { !isActive }
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                require(bounds.outWidth > 0 && bounds.outHeight > 0) { "不是有效图片" }
                val options = BitmapFactory.Options().apply { inSampleSize = 1 }
                while (bounds.outWidth / options.inSampleSize > 256 || bounds.outHeight / options.inSampleSize > 256) {
                    options.inSampleSize *= 2
                }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
            }
            failed = bitmap == null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }
    // 九宫格单元格：整格可点，方形预览区完整显示图片，标题单行省略。
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .background(MiuixTheme.colorScheme.surfaceVariant)
            .border(2.dp, if (selected) MiuixTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(10.dp))
            .clickable(onClick = onSelected).padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().aspectRatio(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.06f)),
            contentAlignment = Alignment.Center
        ) {
            val image = bitmap
            if (image != null) {
                Image(
                    bitmap = image,
                    contentDescription = title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            } else {
                Text(
                    text = if (failed) "预览失败" else "加载中",
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 11.sp
                )
            }
        }
        Text(
            text = title,
            color = MiuixTheme.colorScheme.onSurface,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
        )
    }
}

/** 复用模块统一选择器；确认写入草稿后保留本页，用户手动返回。 */
@Composable
internal fun KeywordReplyContactPicker(
    context: Context, title: String, groups: Boolean, multiple: Boolean, value: String,
    onBack: () -> Unit, onPicked: (String) -> Unit
) {
    val callback by rememberUpdatedState(onPicked)
    val initialValue = remember { value.replace(",", "|").replace(";;;", "|") }
    val request = remember(title, groups, multiple) {
        ContactPickerRequest(title, if (groups) ContactPickerMode.GROUPS else ContactPickerMode.FRIENDS,
            multiple, initialValue, {}, enableLabels = !groups, singleConfirmText = "确认")
    }
    ContactPickerPage(context, request, onBack) { selected -> callback(selected.joinToString(if (multiple) "," else ";;;") { it.id }) }
}

@Composable
internal fun KeywordReplyFavoritePicker(value: String, onBack: () -> Unit, onPicked: (String) -> Unit) {
    val callback by rememberUpdatedState(onPicked)
    val initialValue = remember { value }
    val request = remember { FavoritePickerRequest("选择收藏", initialValue, { callback(it) }, multiSelect = false) }
    FavoritePickerPage(request, onBack)
}
