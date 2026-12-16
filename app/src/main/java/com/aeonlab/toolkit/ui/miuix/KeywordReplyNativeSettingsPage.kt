package com.aeonlab.toolkit.ui.miuix

import android.content.Context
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
