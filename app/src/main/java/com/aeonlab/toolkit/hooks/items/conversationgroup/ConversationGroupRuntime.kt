package com.aeonlab.toolkit.hooks.items.conversationgroup

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.SharedPreferences
import android.database.Cursor
import android.database.MatrixCursor
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.ContextMenu
import android.view.KeyEvent
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.Adapter
import android.widget.AdapterView
import android.widget.TextView
import android.widget.Toast
import com.aeonlab.toolkit.xposed.compat.CompatRuntime
import com.aeonlab.toolkit.xposed.compat.XC_MethodHook
import com.aeonlab.toolkit.dexkit.DexMethodCache
import com.aeonlab.toolkit.hooks.api.core.WeChatApis
import com.aeonlab.toolkit.hooks.api.conversation.WeChatConversationChangeApi
import com.aeonlab.toolkit.hooks.api.contact.WeChatChatroomChangeApi
import com.aeonlab.toolkit.hooks.api.contact.WeChatContactChangeApi
import com.aeonlab.toolkit.hooks.core.ConversationMenuExtensionRegistry
import com.aeonlab.toolkit.hooks.core.ConversationMenuExtensionTarget
import com.aeonlab.toolkit.hooks.core.FeatureContext
import com.aeonlab.toolkit.hooks.core.HookRegistry
import com.aeonlab.toolkit.hooks.items.quickcontactedit.ConversationMenuLocator
import com.aeonlab.toolkit.preferences.AeonLabStorage
import com.aeonlab.toolkit.utils.HLog
import com.aeonlab.toolkit.utils.KavaReflector

import com.aeonlab.toolkit.dexkit.DexMethodCache
import com.aeonlab.toolkit.hooks.api.core.WeChatApis
import com.aeonlab.toolkit.hooks.api.conversation.WeChatConversationChangeApi
import com.aeonlab.toolkit.hooks.api.contact.WeChatChatroomChangeApi
import com.aeonlab.toolkit.hooks.api.contact.WeChatContactChangeApi
import com.aeonlab.toolkit.hooks.core.ConversationMenuExtensionRegistry
import com.aeonlab.toolkit.hooks.core.ConversationMenuExtensionTarget
import com.aeonlab.toolkit.hooks.core.FeatureContext
import com.aeonlab.toolkit.hooks.core.HookRegistry
import com.aeonlab.toolkit.hooks.items.quickcontactedit.ConversationMenuLocator
import com.aeonlab.toolkit.hooks.items.secretfriend.SecretFriendState
import com.aeonlab.toolkit.preferences.AeonLabStorage
import com.aeonlab.toolkit.utils.HLog
import com.aeonlab.toolkit.utils.KavaReflector
import org.json.JSONObject
import org.luckypray.dexkit.query.FindMethod
import org.luckypray.dexkit.query.enums.StringMatchType
import org.luckypray.dexkit.query.matchers.MethodMatcher
import java.lang.ref.WeakReference
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.security.MessageDigest
import java.util.Collections
import java.util.LinkedHashMap
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

object ConversationGroupRuntime {
    private const val TAG = "[AeonLab:ConversationGroup]"
    private const val CACHE_PREFS = "AeonLab_conversation_group_method_cache"
    private const val CACHE_QUERY = "main_conversation_query"
    private const val CACHE_SHARE_RECENT_ADAPTER_RESET = "share_recent_adapter_reset"
    private const val CACHE_SHARE_RECENT_FORWARD_QUERY = "share_recent_forward_query"
    private const val CACHE_PARENT_UPDATE = "conversation_parent_update"
    private const val CACHE_NATIVE_SET_PINNED = "conversation_set_placed_top"
    private const val CACHE_NATIVE_UNSET_PINNED = "conversation_unset_placed_top"
    private const val CACHE_NATIVE_HIDE_CONVERSATION = "hide_conversation"
    private const val CACHE_CLICK = "main_conversation_click"
    private const val CACHE_NATIVE_GROUP_QUERY = "fold_group_conversation_query"
    private const val CACHE_NATIVE_GROUP_CLICK = "fold_group_conversation_click"
    private const val CACHE_NATIVE_GROUP_REFRESH = "fold_group_adapter_refresh"
    private const val CACHE_NATIVE_GROUP_MARK_READ = "fold_group_mark_read"
    private const val CACHE_NATIVE_GROUP_STATUS_NOTIFY = "fold_group_status_notify"
    private const val CACHE_NATIVE_GROUP_MENU_CREATE = "fold_group_menu_create"
    private const val CACHE_NATIVE_GROUP_MENU_CLICK = "fold_group_menu_click"
    private const val QUERY_ANCHOR =
        "select unReadCount, status, isSend, conversationTime, rconversation.username, content"
    private const val SHARE_RECENT_ADAPTER_TAG = "MicroMsg.NewRecentConversationAdapter"
    private const val SHARE_RECENT_RESET_ANCHOR = "resetData: recent forward control switch on"
    private const val SHARE_RECENT_FORWARD_ORDER_ANCHOR =
        "order by case rconversation.username "
    private const val SHARE_RECENT_ERROR_LOG_COOLDOWN_MS = 10_000L
    private const val NATIVE_GROUP_QUERY_ANCHOR = "select * from rconversation where"
    private const val NATIVE_GROUP_PARENT_ANCHOR = "parentRef = '"
    private const val NATIVE_GROUP_REFRESH_ANCHOR = "conversationboxservice"
    private const val NATIVE_GROUP_MARK_READ_ANCHOR = "updateUnreadByTalker %s"
    private const val NATIVE_GROUP_STATUS_ANCHOR = "enterSession %s %s"
    private const val NATIVE_HIDDEN_PARENT = "hidden_conv_parent"
    private const val CLICK_ANCHOR = "null user at position = "
    private const val CLICK_TAG = "MicroMsg.ConversationClickListener"
    private const val NATIVE_GROUP_ACTIVITY =
        "com.tencent.mm.ui.conversation.ConvBoxServiceConversationUI"
    private const val NATIVE_GROUP_FRAGMENT =
        "com.tencent.mm.ui.conversation.ConvBoxServiceConversationUI\$ConvBoxServiceConversationFmUI"
    private const val FRAGMENT_ACTIVITY_SUPPORT = "com.tencent.mm.ui.FragmentActivitySupport"
    private const val CONTACT_USER_EXTRA = "Contact_User"

    /** 分组页自己携带的虚拟 talker。刻意不用 Contact_User，避免微信把它当成会话父级。 */
    private const val GROUP_TALKER_EXTRA = "AeonLab_Group_Talker"
    private const val CHATTING_UI = "com.tencent.mm.ui.chatting.ChattingUI"
    private const val CHAT_USER_EXTRA = "Chat_User"
    private const val NATIVE_GROUP_TAG = "MicroMsg.ConvBoxServiceConversationFmUI"
    private const val NATIVE_GROUP_PLACEHOLDER = "@placeholder_foldgroup"

    /**
     * 是否由我们自己收口分组页的返回（拦截 onBackPressed / dispatchKeyEvent 后 finish）。
     *
     * 原版 Hchat 没有任何退出拦截，分组退出是干净的；我们加上拦截后微信的返回流程被
     * 截断，会留下空白聊天视图、会话行高亮、以及退出后 5 秒内再进分组退化成原生
     * “折叠的群聊 / 暂无群聊”。这里关掉，回到微信原生返回语义，对比验证。
     */
    private const val INTERCEPT_GROUP_PAGE_BACK = true
    private const val VIRTUAL_PREFIX = "wxid_hchat_group_"
    private const val PARENT_PREFIX = "hchat_conv_group:"
    private const val KEY_ORIGINAL_PARENT_REFS = "original_parent_refs"
    private const val MENU_ITEM_ID = 0x48434752
    private const val MENU_TITLE = "聊天分组"
    private const val PAGE_MENU_ITEM_ID = 0x4843474D
    private const val PAGE_MENU_TITLE = "菜单"
    private const val CHILD_MENU_REMOVE_ID = 0x48434760
    private const val CHILD_MENU_MOVE_ID = 0x48434761
    private const val CHILD_MENU_PIN_ID = 0x48434762
    private const val CHILD_MENU_BOTTOM_ID = 0x48434764
    private const val CONVERSATION_TOP_FLAG = 1L shl 62
    private const val PARENT_FAILURE_HISTORY_MAX = 4096
    private const val PARENT_FAILURE_HISTORY_TTL_MS = 24 * 60 * 60 * 1000L

    private val initialized = AtomicBoolean(false)
    private val syncScheduled = AtomicBoolean(false)
    private val syncRequested = AtomicBoolean(false)
    private val hookedMethods = ConcurrentHashMap.newKeySet<Method>()

    /**
     * 分组页正在退出。微信借用的“折叠聊天”页在销毁时会“回到父会话”，而这个父会话是我们
     * 塞进去的虚拟分组 talker，于是 LauncherUI 会切到一个空白聊天视图（对方还不是你的朋友），
     * 用户要按两次返回。退出期间阻断 Contact_User 的读取并清掉 intent，微信就拿不到父会话。
     */
    @Volatile
    private var suspendingParentExtra = false

    /**
     * 微信主界面实例。折叠页退出后微信有可能被系统切到后台，此时 currentActivity() 为 null，
     * 但空白聊天视图仍挂在 LauncherUI 上，所以保留一个弱引用继续检测并退出。
     */
    @Volatile
    private var launcherViewRef: WeakReference<Activity>? = null

    /**
     * 刚退出分组页、可能残留虚拟会话空白聊天视图。用于在 LauncherUI 重新回到前台时再兜一次，
     * 避免微信被系统切到后台期间轮询窗口已经过期。
     */
    private val groupNavigation = ConversationGroupNavigationState()

    // 容器交给真实会话后，由微信管理该 Activity 后续的聊天层可见性。
    private val realChatActivities = Collections.synchronizedSet(
        Collections.newSetFromMap(WeakHashMap<Activity, Boolean>())
    )

    private fun cancelPendingGroupExit() {
        groupNavigation.cancelExit()
        suspendingParentExtra = false
    }

    private fun prepareRealConversation(activity: Activity?) {
        cancelPendingGroupExit()
        if (activity != null) realChatActivities.add(activity)
        showChattingLayer(activity)
    }

    /** 临时诊断：EditText 构造探针是否已安装，以及本次退出已记录的次数。 */
    @Volatile
    private var editTextProbeInstalled = false
    private val editTextProbeCount = java.util.concurrent.atomic.AtomicInteger(0)
    private val menuBindings = Collections.synchronizedMap(
        WeakHashMap<MenuItem, ConversationMenuTarget>()
    )
    private val nativeGroupMenuBindings = Collections.synchronizedMap(
        WeakHashMap<MenuItem, NativeGroupMenuTarget>()
    )
    private val nativeGroupAdapterParents = Collections.synchronizedMap(WeakHashMap<Any, String>())
    private val nativeGroupLongClickListeners = Collections.synchronizedMap(
        WeakHashMap<AdapterView<*>, WeakReference<NativeGroupLongClickBinding>>()
    )
    private val nativeGroupQueryParent = ThreadLocal<String>()
    private val nativeGroupPageParent = ThreadLocal<String>()
    private val nativeGroupLongClickTarget = ThreadLocal<NativeGroupLongClickTarget>()
    private val shareRecentQueryDepth = ThreadLocal<Int>()
    private val expandingShareRecentQuery = ThreadLocal<Boolean>()
    private val shareRecentErrorLogAt = AtomicLong(0L)
    private val automaticAvatarSources = ConcurrentHashMap<String, String>()
    @Volatile private var effectiveConversationSnapshot: EffectiveConversationSnapshot? = null
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "AeonLab-ConversationGroup").apply { isDaemon = true }
    }
    private val lifecycleLock = Any()
    private val installGeneration = AtomicLong()
    private val parentRestoreFailures = LinkedHashMap<String, Long>(128, 0.75f, true)
    private val main = Handler(Looper.getMainLooper())
    private val lifecycleGeneration = AtomicLong()
    @Volatile private var runtimeActive = false
    @Volatile private var preferenceListener: SharedPreferences.OnSharedPreferenceChangeListener? = null
    @Volatile private var conversationSubscription: WeChatConversationChangeApi.Subscription? = null
    @Volatile private var contactSubscription: WeChatContactChangeApi.Subscription? = null
    @Volatile private var chatroomSubscription: WeChatChatroomChangeApi.Subscription? = null
    @Volatile private var parentUpdateMethod: Method? = null
    @Volatile private var nativeGroupRefreshMethod: Method? = null
    @Volatile private var conversationStorage: Any? = null

    @JvmStatic
    fun beginInstall(): Long = installGeneration.incrementAndGet()

    @JvmStatic
    fun isInstallGenerationActive(generation: Long): Boolean =
        installGeneration.get() == generation

    @JvmStatic
    fun install(context: FeatureContext, generation: Long): Boolean = synchronized(lifecycleLock) {
        if (!isInstallGenerationActive(generation)) true else installInternal(context)
    }

    private fun installInternal(context: FeatureContext): Boolean {
        val query = locateQueryMethod(context) ?: return false
        val shareRecentAdapterReset = locateShareRecentAdapterResetMethod(context) ?: return false
        val shareRecentForwardQuery = locateShareRecentForwardQueryMethod(context) ?: return false
        val parentUpdate = locateParentUpdateMethod(context) ?: return false
        val nativeSetPinned = locateNativeSetPinnedMethod(context) ?: return false
        val nativeUnsetPinned = locateNativeUnsetPinnedMethod(context) ?: return false
        val nativeHideConversation = locateNativeHideConversationMethod(context) ?: return false
        val click = locateClickMethod(context) ?: return false
        val nativeGroupQuery = locateNativeGroupQueryMethod(context) ?: return false
        val nativeGroupClick = locateNativeGroupClickMethod(context) ?: return false
        val nativeGroupRefresh = locateNativeGroupRefreshMethod(context) ?: return false
        val nativeGroupMarkRead = locateNativeGroupMarkReadMethod(context) ?: return false
        val nativeGroupStatusNotify = locateNativeGroupStatusNotifyMethod(context)
        val nativeGroupMenuMethods = locateNativeGroupMenuMethods(context)
        val conversationMenu = ConversationMenuLocator.menuCreateMethod(context) { message, throwable ->
            HLog.e("$TAG $message", throwable)
        } ?: return false
        parentUpdateMethod = parentUpdate
        nativeGroupRefreshMethod = nativeGroupRefresh
        val homeProjectionInstalled = ConversationGroupHomeProjection.install(context) {
            effectiveConversationSnapshot?.hiddenHomeIds.orEmpty()
        }
        if (!homeProjectionInstalled) {
            HLog.e("$TAG 首页公众号投影 Hook 安装失败，保留原生首页")
        }
        initializeRuntime(context)
        val generation = lifecycleGeneration.get()
        val queryInstalled = hook(query, object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                if (isExpandingShareRecentQuery()) return
                captureConversationStorage(param.thisObject, parentUpdate, context.hostContext(), generation)
                if (!ConversationGroupStore.isEnabled(context.hostContext())) return
                val cursor = param.result as? Cursor ?: return
                if (isShareRecentQuery()) {
                    val groupedIds = shareGroupedConversationIds(context.hostContext())
                    val expanded = expandShareRecentQuery(query, param, 2, groupedIds)
                    param.result = flattenShareRecentCursor(cursor, expanded, groupedIds)
                    return
                }
                val rootGroups = ConversationGroupStore.load(context.hostContext())
                    .filter { it.parentId == null }
                param.result = reorderVirtualGroupRows(filterProjectedOfficialRows(context.hostContext(), cursor), rootGroups)
            }
        })
        val shareRecentAdapterInstalled = hook(
            shareRecentAdapterReset,
            object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    enterShareRecentQuery()
                }

                override fun afterHookedMethod(param: MethodHookParam) {
                    leaveShareRecentQuery()
                }
            }
        )
        val shareRecentForwardQueryInstalled = hook(
            shareRecentForwardQuery,
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    if (isExpandingShareRecentQuery() || !isShareRecentQuery() ||
                        !ConversationGroupStore.isEnabled(context.hostContext())
                    ) {
                        return
                    }
                    val cursor = param.result as? Cursor ?: return
                    val groupedIds = shareGroupedConversationIds(context.hostContext())
                    val expanded = expandShareRecentQuery(
                        shareRecentForwardQuery,
                        param,
                        3,
                        groupedIds,
                        candidateListArgumentIndex = 0
                    )
                    param.result = flattenShareRecentCursor(cursor, expanded, groupedIds)
                }
            }
        )
        val clickInstalled = hook(click, groupClickHook())
        val nativeGroupQueryInstalled = hook(nativeGroupQuery, object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val parent = nativeGroupQueryParent.get()?.takeIf(::isVirtualTalker) ?: return
                if (param.args?.getOrNull(2) == NATIVE_GROUP_REFRESH_ANCHOR) {
                    param.args[0] = 0
                    param.args[2] = parent
                }
            }

            override fun afterHookedMethod(param: MethodHookParam) {
                val parent = nativeGroupQueryParent.get()?.takeIf(::isVirtualTalker) ?: return
                val cursor = param.result as? Cursor ?: return
                val excluded = (param.args?.getOrNull(1) as? List<*>)
                    .orEmpty().filterIsInstance<String>().toSet()
                val limit = param.args?.getOrNull(3) as? Int ?: 0
                val merged = if (param.args?.getOrNull(0) == 0) {
                    mergeProjectedOfficialRows(context.hostContext(), parent, cursor, excluded, limit)
                } else cursor
                param.result = reorderNativeGroupCursor(context.hostContext(), parent, merged)
            }
        })
        val nativeGroupClickInstalled = hook(nativeGroupClick, nativeGroupClickHook())
        val nativeGroupRefreshInstalled = hook(nativeGroupRefresh, object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                nativeGroupQueryParent.remove()
                nativeGroupAdapterParents[param.thisObject]
                    ?.takeIf(::isVirtualTalker)
                    ?.let(nativeGroupQueryParent::set)
            }

            override fun afterHookedMethod(param: MethodHookParam) {
                nativeGroupQueryParent.remove()
            }
        })
        val nativeGroupMarkReadInstalled = hook(nativeGroupMarkRead, object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                if (isVirtualTalker(param.args?.getOrNull(0) as? String)) {
                    param.result = false
                }
            }
        })
        val nativeSetPinnedInstalled = hook(
            nativeSetPinned,
            nativeGroupPinnedHook(context.hostContext(), pinned = true)
        )
        val nativeUnsetPinnedInstalled = hook(
            nativeUnsetPinned,
            nativeGroupPinnedHook(context.hostContext(), pinned = false)
        )
        val nativeHideConversationInstalled = hook(
            nativeHideConversation,
            nativeHideConversationHook(nativeHideConversation)
        )
        val nativeGroupStatusInstalled = nativeGroupStatusNotify?.let { method ->
            hook(method, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    if (isVirtualTalker(nativeGroupPageParent.get()) &&
                        param.args?.getOrNull(0) == NATIVE_GROUP_PLACEHOLDER
                    ) {
                        param.setResult(null)
                    }
                }
            })
        } ?: true
        val nativePageInstalled = installNativeGroupPageHooks(context)
        nativeGroupMenuMethods?.let { methods ->
            val clickInstalled = hook(
                methods.click,
                object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        handleNativeGroupChildMenuClick(param)
                    }
                }
            )
            val createInstalled = clickInstalled && hook(
                methods.create,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        appendNativeGroupChildMenu(param)
                    }
                }
            )
            if (!clickInstalled || !createInstalled) {
                HLog.e("$TAG 微信原生分组长按菜单 Hook 安装不完整，已保留原生菜单")
            }
        }
        val conversationMenuInstalled = hook(conversationMenu, object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                addConversationGroupMenuItem(param)
            }
        })
        return homeProjectionInstalled && queryInstalled && shareRecentAdapterInstalled &&
            shareRecentForwardQueryInstalled && clickInstalled &&
            nativeGroupQueryInstalled && nativeGroupClickInstalled && nativeGroupRefreshInstalled &&
            nativeGroupMarkReadInstalled && nativeSetPinnedInstalled && nativeUnsetPinnedInstalled &&
            nativeHideConversationInstalled && nativeGroupStatusInstalled && nativePageInstalled &&
            conversationMenuInstalled
    }

    @JvmStatic
    fun syncAsync(context: Context) {
        val appContext = context.applicationContext
        val generation = synchronized(lifecycleLock) {
            if (!runtimeActive) return
            syncRequested.set(true)
            if (!syncScheduled.compareAndSet(false, true)) return
            lifecycleGeneration.get()
        }
        executor.execute {
            try {
                do {
                    synchronized(lifecycleLock) {
                        if (!isRuntimeGenerationActive(generation)) return@execute
                        syncRequested.set(false)
                    }
                    runCatching { syncDatabase(appContext, generation) }
                        .onFailure { HLog.e("$TAG 同步聊天分组失败: ${it.message}", it) }
                } while (runtimeActive && generation == lifecycleGeneration.get() && syncRequested.get())
            } finally {
                syncScheduled.set(false)
                if (runtimeActive && syncRequested.get()) {
                    syncAsync(appContext)
                }
            }
        }
    }

    @JvmStatic
    fun destroy(context: FeatureContext) = synchronized(lifecycleLock) {
        installGeneration.incrementAndGet()
        runtimeActive = false
        lifecycleGeneration.incrementAndGet()
        preferenceListener?.let {
            runCatching {
                AeonLabStorage.preferences(context.hostContext(), ConversationGroupStore.PREFS_NAME)
                    .unregisterOnSharedPreferenceChangeListener(it)
            }
        }
        preferenceListener = null
        conversationSubscription?.unsubscribe()
        contactSubscription?.unsubscribe()
        chatroomSubscription?.unsubscribe()
        conversationSubscription = null
        contactSubscription = null
        chatroomSubscription = null
        initialized.set(false)
        syncRequested.set(false)
        effectiveConversationSnapshot = null
        automaticAvatarSources.clear()
        synchronized(parentRestoreFailures) { parentRestoreFailures.clear() }
        conversationStorage = null
        parentUpdateMethod = null
        nativeGroupRefreshMethod = null
        hookedMethods.clear()
        synchronized(menuBindings) { menuBindings.clear() }
        synchronized(nativeGroupMenuBindings) { nativeGroupMenuBindings.clear() }
        synchronized(nativeGroupAdapterParents) { nativeGroupAdapterParents.clear() }
        nativeGroupQueryParent.remove()
        nativeGroupPageParent.remove()
        nativeGroupLongClickTarget.remove()
        shareRecentQueryDepth.remove()
        expandingShareRecentQuery.remove()
        main.removeCallbacksAndMessages(null)
        clearNativeGroupLongClickListeners()
        ConversationGroupQuickDialog.closeAll()
        ConversationGroupQuickDialog.cancelPendingDocuments()
        ConversationGroupSendPicker.cancelAll()
        ConversationGroupTask.cancelAll()
        ConversationDndRefresh.cancelAll()
    }

    @JvmStatic
    fun virtualTalker(groupId: String): String = VIRTUAL_PREFIX + stableGroupKey(groupId)

    @JvmStatic
    fun isVirtualTalker(value: String?): Boolean = value?.startsWith(VIRTUAL_PREFIX) == true

    /**
     * Returns the real conversation whose avatar should represent an automatic
     * group avatar. The virtual talker remains the conversation identity while
     * this value is used as the native avatar cache key.
     */
    @JvmStatic
    fun automaticAvatarSource(talker: String?): String? {
        return talker?.takeIf(::isVirtualTalker)?.let(automaticAvatarSources::get)
    }

    internal fun effectiveConversationIdsForPicker(
        groups: List<ConversationGroup>
    ): Map<String, List<String>> {
        val snapshot = effectiveConversationSnapshot ?: return emptyMap()
        return if (snapshot.account == ConversationGroupStore.accountKey() && snapshot.groups == groups) {
            snapshot.conversationIds
        } else emptyMap()
    }

    private fun initializeRuntime(context: FeatureContext) {
        if (!initialized.compareAndSet(false, true)) return
        runtimeActive = true
        lifecycleGeneration.incrementAndGet()
        val generation = lifecycleGeneration.get()
        val prefs = AeonLabStorage.preferences(context.hostContext(), ConversationGroupStore.PREFS_NAME)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (runtimeActive && generation == lifecycleGeneration.get() &&
                (key == ConversationGroupStore.KEY_ENABLE || key == ConversationGroupStore.KEY_DATA)
            ) {
                syncAsync(context.hostContext())
            }
        }
        preferenceListener = listener
        prefs.registerOnSharedPreferenceChangeListener(listener)
        conversationSubscription = WeChatApis.conversationChanges()?.subscribe { change ->
            if (!runtimeActive || generation != lifecycleGeneration.get()) return@subscribe
            val groups = ConversationGroupStore.load(context.hostContext())
            val affectedTalkers = change?.affectedUsernames()?.toList().orEmpty()
                .filterNot(::isVirtualTalker)
            val hiddenNativeHome = effectiveConversationSnapshot?.hiddenHomeIds.orEmpty()
                .any { it in ConversationGroupHomeVisibility.nativeParents }
            val parentOnlyUpdate = change?.databaseChange?.values?.let { values ->
                values.containsKey("parentRef") && values.keySet().all {
                    it == "parentRef" || it == "username"
                }
            } == true
            if (!parentOnlyUpdate && affectedTalkers.isNotEmpty() &&
                (groups.any { it.automaticGroupingEnabled } || affectedTalkers.any { talker ->
                    talker.isNotBlank() &&
                        ConversationGroupStore.conversationOwner(groups, talker) != null
                } || hiddenNativeHome && affectedTalkers.any { it.startsWith("gh_") })) {
                syncAsync(context.hostContext())
            }
        }
        contactSubscription = WeChatApis.contactChanges()?.subscribe { change ->
            if (!runtimeActive || generation != lifecycleGeneration.get()) return@subscribe
            val groups = ConversationGroupStore.load(context.hostContext())
            val databaseChange = change?.databaseChange
            val talker = change?.wxId().orEmpty().ifBlank {
                databaseChange?.takeIf {
                    it.whereClause?.contains("username", ignoreCase = true) == true
                }?.whereArgs?.firstOrNull(String::isNotBlank).orEmpty()
            }
            val automaticGroupingChanged = groups.any { it.automaticGroupingEnabled }
            val mutedUnreadChanged = databaseChange?.table.equals("rcontact", ignoreCase = true) &&
                groups.any { it.unreadCountMode == ConversationGroupUnreadMode.EXCLUDE_MUTED } &&
                (talker.isBlank() || ConversationGroupStore.conversationOwner(groups, talker) != null)
            if (!isVirtualTalker(talker) && (automaticGroupingChanged || mutedUnreadChanged)) {
                syncAsync(context.hostContext())
            }
        }
        chatroomSubscription = WeChatApis.chatroomChanges()?.subscribe {
            if (!runtimeActive || generation != lifecycleGeneration.get()) return@subscribe
            val groups = ConversationGroupStore.load(context.hostContext())
            if (groups.any {
                    it.automaticGroupingEnabled ||
                        it.unreadCountMode == ConversationGroupUnreadMode.EXCLUDE_MUTED
                }) {
                syncAsync(context.hostContext())
            }
        }
        syncAsync(context.hostContext())
    }

    private fun groupClickHook(): XC_MethodHook {
        return object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val adapter = param.args?.getOrNull(0) as? AdapterView<*> ?: return
                val view = param.args?.getOrNull(1) as? View ?: return
                val position = param.args?.getOrNull(2) as? Int ?: return
                val item = runCatching { adapter.getItemAtPosition(position) }.getOrNull() ?: return
                val talker = virtualTalkerFromItem(item) ?: return
                val activity = findActivity(view.context) ?: return
                param.setResult(null)
                main.post {
                    val groupId = ConversationGroupStore.load(activity)
                        .firstOrNull { virtualTalker(it.id) == talker }
                        ?.id ?: return@post
                    showGroup(activity, groupId)
                }
            }
        }
    }

    private fun nativeGroupPinnedHook(context: Context, pinned: Boolean): XC_MethodHook {
        return object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                if (param.result as? Boolean != true) return
                val talker = param.args?.getOrNull(0) as? String
                if (!isVirtualTalker(talker)) return
                val group = ConversationGroupStore.load(context)
                    .firstOrNull { virtualTalker(it.id) == talker }
                    ?: return
                if (group.pinned == pinned) return
                if (!ConversationGroupStore.updateGroup(context, group.copy(pinned = pinned))) {
                    HLog.e("$TAG 同步微信原生分组置顶状态失败: talker=$talker pinned=$pinned")
                }
            }
        }
    }

    private fun nativeHideConversationHook(method: Method): XC_MethodHook {
        return object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val talker = (param.args?.getOrNull(0) as? String)?.trim().orEmpty()
                if (talker.isEmpty() || isVirtualTalker(talker)) return
                val parent = WeChatApis.database()?.queryFirstString(
                    "SELECT IFNULL(parentRef,'') AS parentRef " +
                        "FROM rconversation WHERE username=? LIMIT 1",
                    arrayOf(talker),
                    "parentRef"
                ).orEmpty()
                if (!isVirtualTalker(parent)) return

                if (WeChatApis.conversations()?.deleteConversation(talker) == true) {
                    param.setResult(null)
                } else {
                    HLog.e(
                        "$TAG 隐藏分组会话失败，继续执行微信原逻辑: " +
                            "talker=$talker method=${method.toGenericString()}"
                    )
                }
            }
        }
    }

    private fun addConversationGroupMenuItem(param: XC_MethodHook.MethodHookParam) {
        val menu = param.args?.getOrNull(0) as? ContextMenu ?: return
        val view = param.args?.getOrNull(1) as? View ?: return
        val activity = findActivity(view.context) ?: return
        if (!ConversationGroupStore.isEnabled(activity)) return
        if (!installConversationMenuClickHook(param.thisObject)) return
        val talker = conversationMenuTalker(param.thisObject) ?: return

        menu.removeItem(MENU_ITEM_ID)
        val groupId = runCatching { menu.getItem(0).groupId }.getOrDefault(0)
        val item = menu.add(groupId, MENU_ITEM_ID, 0, MENU_TITLE)
        moveMenuItemToFront(menu, item)
        menuBindings[item] = ConversationMenuTarget(activity, talker)
    }

    private fun installConversationMenuClickHook(listener: Any?): Boolean {
        listener ?: return false
        val method = KavaReflector.declaredFields(listener.javaClass)
            .asSequence()
            .filterNot { Modifier.isStatic(it.modifiers) }
            .mapNotNull { field -> KavaReflector.readField(field, listener) }
            .mapNotNull { callback ->
                KavaReflector.findMethod(
                    callback.javaClass,
                    "onMMMenuItemSelected",
                    MenuItem::class.java,
                    Integer.TYPE
                )
            }
            .firstOrNull { candidate ->
                candidate.returnType == Void.TYPE &&
                    candidate.declaringClass.name.startsWith("com.tencent.mm.ui.conversation.")
            } ?: return false
        return hook(method, object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val item = param.args?.getOrNull(0) as? MenuItem ?: return
                if (item.itemId != MENU_ITEM_ID) return
                val target = menuBindings.remove(item) ?: return
                param.setResult(null)
                main.post {
                    val activity = target.activity.get() ?: return@post
                    if (!activity.isFinishing && !activity.isDestroyed) {
                        ConversationGroupQuickDialog.show(
                            activity = activity,
                            talker = target.talker,
                            onChanged = { syncAsync(activity) }
                        )
                    }
                }
            }
        })
    }

    private fun conversationMenuTalker(listener: Any?): String? {
        listener ?: return null
        val database = WeChatApis.database() ?: return null
        var current: Class<*>? = listener.javaClass
        while (current != null && current != Any::class.java) {
            val talker = KavaReflector.declaredFields(current)
                .asSequence()
                .filter { field ->
                    field.type == String::class.java && !Modifier.isStatic(field.modifiers)
                }
                .mapNotNull { field -> KavaReflector.readField(field, listener) as? String }
                .map(String::trim)
                .filter(String::isNotEmpty)
                .distinct()
                .firstOrNull { candidate ->
                    database.queryFirstString(
                        "SELECT username FROM rconversation WHERE username=? LIMIT 1",
                        arrayOf(candidate),
                        "username"
                    ) == candidate
                }
            if (talker != null) return talker
            current = current.superclass
        }
        return null
    }

    private fun moveMenuItemToFront(menu: ContextMenu, item: MenuItem) {
        var current: Class<*>? = menu.javaClass
        while (current != null && current != Any::class.java) {
            for (field in KavaReflector.declaredFields(current)) {
                if (!java.util.List::class.java.isAssignableFrom(field.type)) continue
                @Suppress("UNCHECKED_CAST")
                val items = KavaReflector.readField(field, menu) as? MutableList<Any?> ?: continue
                val index = items.indexOfFirst { candidate ->
                    candidate === item || (candidate as? MenuItem)?.itemId == MENU_ITEM_ID
                }
                if (index > 0) {
                    runCatching {
                        val moved = items.removeAt(index)
                        items.add(0, moved)
                    }
                }
                if (index >= 0) return
            }
            current = current.superclass
        }
    }

    private fun nativeGroupClickHook(): XC_MethodHook {
        return object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                val fragment = nativeGroupFragmentFromListener(param.thisObject)
                if (fragment == null) {
                    // 首页会话列表：点到虚拟分组行时不能交给微信的默认聊天入口，否则它会先给
                    // 这个不存在的 talker 建一张空白聊天视图（藏在分组页底下，分组页一关闭就
                    // 露出来），而该视图不在 LauncherUI 的返回栈里，返回键关不掉它。
                    handleHomeVirtualGroupClick(param)
                    return
                }
                if (!isVirtualGroupFragment(fragment)) return
                val adapter = param.args?.getOrNull(0) as? AdapterView<*> ?: return
                val view = param.args?.getOrNull(1) as? View ?: return
                val position = param.args?.getOrNull(2) as? Int ?: return
                val item = runCatching { adapter.getItemAtPosition(position) }.getOrNull() ?: return
                val talker = conversationTalkerFromItem(item)
                val activity = findActivity(view.context) ?: return
                param.setResult(null)
                if (talker.isNullOrBlank()) {
                    HLog.e("$TAG 微信原生分组列表无法解析会话: item=${item.javaClass.name}")
                    return
                }
                cancelPendingGroupExit()
                val protectedHere = !isVirtualTalker(talker) && realChatActivities.add(activity)
                main.post {
                    if (activity.isFinishing || activity.isDestroyed) return@post
                    val child = ConversationGroupStore.load(activity)
                        .firstOrNull { virtualTalker(it.id) == talker }
                    if (child != null) {
                        showGroup(activity, child.id)
                    } else {
                        // 打开子会话前先把页面打开时被隐藏的聊天层恢复出来，否则微信把聊天页
                        // 渲染进同一层 ChattingUILayout 也是不可见的（“点不进去”）。
                        showChattingLayer(activity)
                        if (!openNativeGroupConversation(fragment, talker) &&
                            WeChatApis.conversations()?.openChat(talker) != true
                        ) {
                            if (protectedHere) realChatActivities.remove(activity)
                            HLog.e("$TAG 打开分组内会话失败: talker=$talker")
                        }
                    }
                }
            }
        }
    }

    /** 首页会话列表点击到虚拟分组行：直接打开分组页，吞掉微信默认的聊天入口。 */
    private fun handleHomeVirtualGroupClick(param: XC_MethodHook.MethodHookParam) {
        val adapter = param.args?.getOrNull(0) as? AdapterView<*> ?: return
        val view = param.args?.getOrNull(1) as? View ?: return
        val position = param.args?.getOrNull(2) as? Int ?: return
        val item = runCatching { adapter.getItemAtPosition(position) }.getOrNull() ?: return
        val talker = conversationTalkerFromItem(item) ?: return
        if (!isVirtualTalker(talker)) return
        val activity = findActivity(view.context) ?: return
        param.setResult(null)
        HLog.e(
            "$TAG 首页点击虚拟分组行，拦截微信默认聊天入口: talker=$talker",
            RuntimeException("homeVirtualGroupClick")
        )
        main.post {
            val group = ConversationGroupStore.load(activity)
                .firstOrNull { virtualTalker(it.id) == talker }
            if (group != null) {
                showGroup(activity, group.id)
            } else {
                HLog.e("$TAG 首页点击未找到对应分组: talker=$talker")
            }
        }
    }

    private fun showGroup(activity: Activity, groupId: String) {
        val group = ConversationGroupStore.load(activity).firstOrNull { it.id == groupId } ?: return
        val talker = virtualTalker(group.id)
        cancelPendingGroupExit()
        runCatching {
            activity.startActivity(
                Intent().setClassName(activity, NATIVE_GROUP_ACTIVITY).apply {
                    // 关键：不要用微信的 Contact_User 传虚拟 talker。微信看到它是“会话父级”就会
                    // 按聊天页渲染（退出时还会切到那个会话），于是出现空白聊天页和会话行高亮。
                    // 换用自己的 extra，只在 fragment 的 getStringExtra 处补给它自己看。
                    putExtra(GROUP_TALKER_EXTRA, talker)
                }
            )
        }.onFailure {
            HLog.e("$TAG 打开微信原生分组页面失败: group=${group.id} ${it.message}", it)
        }
    }

    private fun installNativeGroupPageHooks(context: FeatureContext): Boolean {
        runCatching { logLauncherChatMethods(context) }
        // 分组页退出前先切断“父会话”：清 intent 并让 getStringExtra 在退出窗口内返回 null。
        fun beginGroupPageExit(activity: Activity) {
            suspendingParentExtra = true
            val exitGeneration = groupNavigation.beginExit()
            editTextProbeCount.set(0)
            runCatching { activity.intent?.removeExtra(GROUP_TALKER_EXTRA) }
            runCatching { activity.intent?.removeExtra(CONTACT_USER_EXTRA) }
            main.postDelayed({
                if (groupNavigation.generation == exitGeneration) suspendingParentExtra = false
            }, 5000)
            main.postDelayed({ groupNavigation.finishExit(exitGeneration) }, 20000)
            // 微信在折叠页销毁后会把 LauncherUI 切到“父会话”聊天视图（实测是内嵌视图，容器是
            // com.tencent.mm.ui.tools.TestTimeForChatting，不是独立 ChattingUI Activity）。我们的
            // 父会话是虚拟 talker，所以那是一张空白页。
            // 关键：该内嵌聊天视图不参与 LauncherUI 的返回栈，但返回键对它有效（实测一次返回即
            // 回到会话列表）。所以这里短轮询，命中后按一次、复查一次，绝不在会话列表上空按
            // （空按会把微信退到后台，前几版正是这样失效的）。
            var sweepTries = 0
            var backAttempts = 0
            var hitStreak = 0
            var chainLogged = false
            val sweepAction = object : Runnable {
                override fun run() {
                    if (!groupNavigation.isCurrentExit(exitGeneration)) return
                    sweepTries++
                    val resumed = runCatching {
                        WeChatApis.currentActivity()?.currentActivity()
                    }.getOrNull()
                    // 微信可能已经被系统切到后台（此时 currentActivity() 为 null），
                    // 但空白聊天视图仍挂在 LauncherUI 上，所以取不到前景 Activity 时用弱引用兜底。
                    val launcher = resumed?.takeIf { it.javaClass.name.endsWith("ui.LauncherUI") }
                        ?: launcherViewRef?.get()?.takeIf { !it.isFinishing }
                    val name = launcher?.javaClass?.name ?: resumed?.javaClass?.name ?: "null"
                    if (launcher == null) {
                        if (sweepTries % 3 == 1) {
                            HLog.e(
                                "$TAG sweep#$sweepTries 跳过: activity=$name",
                                RuntimeException("sweepProbe")
                            )
                        }
                    } else {
                        val hit = hasChattingView(launcher.window?.decorView)
                        if (hit || sweepTries % 3 == 1) {
                            HLog.e(
                                "$TAG sweep#$sweepTries activity=$name chattingView=$hit streak=$hitStreak back=$backAttempts",
                                RuntimeException("sweepProbe")
                            )
                        }
                        if (hit) {
                            hitStreak++
                            if (!chainLogged) {
                                chainLogged = true
                                HLog.e(
                                    "$TAG 分组页退出后出现空白聊天视图 chain=" +
                                        describeViewChain(
                                            findChattingEditText(launcher.window?.decorView)
                                        ),
                                    RuntimeException("observedChattingView")
                                )
                            }
                            // 这个内嵌聊天视图不在 LauncherUI 的返回栈里，但返回键对它有效
                            // （实测：空白页按一次返回即回到会话列表）。按一次复查一次，最多 3 次。
                            if (hitStreak >= 2 && backAttempts < 3 &&
                                resumed === launcher
                            ) {
                                backAttempts++
                                hitStreak = 0
                                HLog.e(
                                    "$TAG 调用宿主接口关闭空白聊天视图 attempt=$backAttempts",
                                    RuntimeException("pressBackForVirtualChat")
                                )
                                val how = closeVirtualChattingView(launcher, backAttempts)
                                HLog.e(
                                    "$TAG 关闭空白聊天视图 attempt=$backAttempts 方式=$how",
                                    RuntimeException("closeVirtualChattingView")
                                )
                            }
                        } else {
                            hitStreak = 0
                            if (chainLogged) {
                                HLog.e(
                                    "$TAG 空白聊天视图已关闭，回到会话列表",
                                    RuntimeException("observedChattingGone")
                                )
                                groupNavigation.finishExit(exitGeneration)
                                return
                            }
                        }
                    }
                    if (sweepTries < 50) main.postDelayed(this, 300)
                }
            }
            main.postDelayed(sweepAction, 300)
        }
        // 记录 LauncherUI 实例：折叠页退出后微信可能被系统切到后台（currentActivity() 为 null），
        // 但空白聊天视图仍挂在 LauncherUI 上，靠这个弱引用继续检测并退出。
        runCatching {
            val launcherClass = KavaReflector.loadClass(
                "com.tencent.mm.ui.LauncherUI",
                context.hostClassLoader()
            ) ?: return@runCatching false
            val remember = object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val activity = param.thisObject as? Activity ?: return
                    launcherViewRef = WeakReference(activity)
                    // 首页列表点击：在微信之前把虚拟分组行吞掉（不依赖 DexKit 锚点）。
                    runCatching { installHomeListClickHook(activity) }
                    // 首页顶部「全局批量操作」入口。LauncherUI 是四个 Tab 共用容器，
                    // ActionBar 可能被重建，所以每次 onCreate/onResume/onNewIntent 都幂等补挂一次。
                    runCatching { ConversationGlobalMenu.ensureTopEntry(activity) }
                    if (!groupNavigation.pendingExit || activity.isFinishing) return
                    val exitGeneration = groupNavigation.generation
                    // 退出分组页时 LauncherUI 会把虚拟父会话的空白聊天视图挂上来。先在恢复这一帧
                    // 把它藏掉，用户就不会看到「空白页闪一下再被返回键关掉」；返回键仍按原逻辑下发，
                    // 用来把这个不在返回栈里的内嵌视图真正销毁。
                    if (findChattingEditText(activity.window?.decorView) != null) {
                        hideChattingLayer(activity)
                    }
                    // 刚退出分组页：如果 LauncherUI 恢复时已经挂着空白聊天视图，直接下发一次返回键。
                    main.postDelayed({
                        if (!groupNavigation.isCurrentExit(exitGeneration) || activity.isFinishing) return@postDelayed
                        if (WeChatApis.currentActivity()?.currentActivity() !== activity) return@postDelayed
                        val edit = findChattingEditText(activity.window?.decorView)
                            ?: return@postDelayed
                        HLog.e(
                            "$TAG LauncherUI 恢复时存在空白聊天视图，下发返回键 chain=" +
                                describeViewChain(edit),
                            RuntimeException("resumeChattingView")
                        )
                        runCatching { closeVirtualChattingView(activity, 1) }
                    }, 400)
                }
            }
            listOf(
                KavaReflector.findMethodRecursive(launcherClass, "onCreate", Bundle::class.java),
                KavaReflector.findMethodRecursive(launcherClass, "onResume"),
                KavaReflector.findMethodRecursive(launcherClass, "onPostResume"),
                KavaReflector.findMethodRecursive(launcherClass, "onWindowFocusChanged", java.lang.Boolean.TYPE),
                KavaReflector.findMethodRecursive(launcherClass, "onNewIntent", Intent::class.java)
            ).filterNotNull().forEach { hook(it, remember) }
        }
        // 特性是在 LauncherUI 的 onCreate 之后才装载的，那之后没有 onResume 就意味着
        // 没人再去补挂顶部入口（实测表现为「必须进一次分组再退出来」才出现）。
        // 这里主动补几次：拿到当前正在跑的 LauncherUI 调一次幂等挂载。
        repeat(3) { round ->
            main.postDelayed({
                runCatching {
                    currentLauncherActivity()?.let { ConversationGlobalMenu.ensureTopEntry(it) }
                }
            }, 1200L * (round + 1))
        }
        // 临时诊断探针：虚拟分组的空白聊天视图里必定有一个 EditText 输入框（首页会话列表没有）。
        // 只在“刚退出分组页”的窗口期内记录它的构造调用栈，用来定位微信把聊天视图挂上来的真实入口；
        // 定位到之后改为在该入口精准拦截，不再依赖“返回后再补救”。
        if (!editTextProbeInstalled) {
            runCatching {
                val probe = object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val index = editTextProbeCount.incrementAndGet()
                        if (index > 24) return
                        val trace = Throwable().stackTrace.drop(1)
                        val outer = trace.takeLast(20)
                            .joinToString(" | ") {
                                it.className.substringAfterLast('.') + "." + it.methodName
                            }
                        val host = runCatching {
                            val ctx = param.args?.firstOrNull() as? Context
                            ctx?.let { findActivity(it) }?.javaClass?.simpleName ?: "?"
                        }.getOrDefault("?")
                        HLog.e(
                            "$TAG editTextProbe#$index host=$host " +
                                "pending=${groupNavigation.pendingExit} outer=$outer",
                            RuntimeException("editTextProbe")
                        )
                    }
                }
                listOf(
                    KavaReflector.findConstructor(
                        android.widget.EditText::class.java,
                        Context::class.java
                    ),
                    KavaReflector.findConstructor(
                        android.widget.EditText::class.java,
                        Context::class.java,
                        android.util.AttributeSet::class.java
                    )
                ).filterNotNull().forEach { CompatRuntime.hook(it, probe) }
                editTextProbeInstalled = true
            }.onFailure {
                HLog.e("$TAG EditText 探针安装失败: ${it.message}", it)
            }
        }
        val fragmentClass = KavaReflector.loadClass(NATIVE_GROUP_FRAGMENT, context.hostClassLoader())
            ?: return false
        val lifecycle = KavaReflector.findDeclaredMethod(
            fragmentClass,
            "onActivityCreated",
            Bundle::class.java
        ) ?: return false
        val fragmentActivitySupport = KavaReflector.loadClass(
            FRAGMENT_ACTIVITY_SUPPORT,
            context.hostClassLoader()
        ) ?: return false
        val getStringExtra = KavaReflector.findDeclaredMethod(
            fragmentActivitySupport,
            "getStringExtra",
            String::class.java
        ) ?: return false
        val parentExtraInstalled = hook(getStringExtra, object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                if (param.thisObject!!.javaClass.name != NATIVE_GROUP_FRAGMENT ||
                    param.args?.getOrNull(0) != CONTACT_USER_EXTRA
                ) {
                    return
                }
                val activity = (KavaReflector.invokeMethod(param.thisObject, "getActivity")
                    ?: KavaReflector.invokeMethod(param.thisObject, "thisActivity")) as? Activity
                    ?: return
                val talker = activity.intent?.getStringExtra(GROUP_TALKER_EXTRA)
                    ?.takeIf(::isVirtualTalker) ?: return
                if (suspendingParentExtra && (activity.isFinishing || activity.isDestroyed)) {
                    // 只有“正在关闭的那个页面”才需要切断父会话。之前这里是全局 5 秒开关，
                    // 结果退出后马上再进分组时，新页面也拿不到 talker，退化成微信原生的
                    // “折叠的群聊 / 暂无群聊”。
                    param.setResult(null)
                    return
                }
                param.result = talker
            }
        })
        val lifecycleInstalled = hook(lifecycle, object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                customizeNativeGroupPage(param.thisObject, context.hostContext())
            }
        })
        // 微信这个“折叠聊天”页原生的返回语义是“回到父会话”。我们借它承载聊天分组时，
        // 父会话是虚拟 talker（wxid_hchat_group_*），它并不真实存在，于是返回会打开一个
        // 空白聊天页（“对方还不是你的朋友 / N 条新消息”），用户必须再按一次返回才能退出分组页。
        // 这里把分组页的返回收口为 finish：嵌套子分组时自然退回上一层分组页。
        val groupActivityClass = KavaReflector.loadClass(
            NATIVE_GROUP_ACTIVITY,
            context.hostClassLoader()
        )
        fun isVirtualGroupPage(activity: Any?): Boolean {
            val target = activity as? Activity ?: return false
            if (target.isFinishing) return false
            return (target.intent?.getStringExtra(GROUP_TALKER_EXTRA)
                ?: target.intent?.getStringExtra(CONTACT_USER_EXTRA))?.let(::isVirtualTalker) == true
        }
        var backHookInstalled = false
        if (groupActivityClass != null && INTERCEPT_GROUP_PAGE_BACK) {
            KavaReflector.findMethodRecursive(groupActivityClass, "onBackPressed")?.let { method ->
                backHookInstalled = hook(method, object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val activity = param.thisObject as? Activity ?: return
                        if (!isVirtualGroupPage(activity)) return
                        // 聊天与分组共用 Activity，先由微信收起聊天层。
                        if (hasChattingView(activity.window?.decorView)) return
                        beginGroupPageExit(activity)
                        param.setResult(null)
                        runCatching { activity.finish() }.onFailure {
                            HLog.e("$TAG 关闭微信原生分组页面失败: ${it.message}", it)
                        }
                    }
                }) || backHookInstalled
            }
            // 手势/按键返回未必都经过 onBackPressed，dispatchKeyEvent 一并收口。
            KavaReflector.findMethodRecursive(
                groupActivityClass,
                "dispatchKeyEvent",
                KeyEvent::class.java
            )?.let { method ->
                backHookInstalled = hook(method, object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val event = param.args?.firstOrNull { it is KeyEvent } as? KeyEvent
                            ?: return
                        if (event.keyCode != KeyEvent.KEYCODE_BACK) return
                        val activity = param.thisObject as? Activity ?: return
                        if (!isVirtualGroupPage(activity)) return
                        // 聊天与分组共用 Activity，先由微信收起聊天层。
                        if (hasChattingView(activity.window?.decorView)) return
                        if (event.action == KeyEvent.ACTION_UP) {
                            beginGroupPageExit(activity)
                            runCatching { activity.finish() }.onFailure {
                                HLog.e("$TAG 关闭微信原生分组页面失败: ${it.message}", it)
                            }
                        }
                        param.result = true
                    }
                }) || backHookInstalled
            }
        }
        if (INTERCEPT_GROUP_PAGE_BACK && !backHookInstalled) {
            HLog.e("$TAG 微信原生分组页返回收口 Hook 安装失败，返回时可能打开空白聊天页")
        }
        // 兜底：虚拟分组会话（wxid_hchat_group_*）没有真实会话数据，任何入口打开它的聊天页
        // 都只能得到一个“对方还不是你的朋友 / N 条新消息”的空白页，这里直接关掉并记录来源。
        val chattingUiClass = KavaReflector.loadClass(CHATTING_UI, context.hostClassLoader())
        val virtualChatBlocked = if (chattingUiClass != null) {
            KavaReflector.findMethodRecursive(chattingUiClass, "onCreate", Bundle::class.java)
                ?.let { method ->
                    hook(method, object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam) {
                            val activity = param.thisObject as? Activity ?: return
                            val talker = activity.intent?.getStringExtra(CHAT_USER_EXTRA) ?: return
                            if (!isVirtualTalker(talker)) {
                                cancelPendingGroupExit()
                                return
                            }
                            val callers = Throwable().stackTrace
                                .drop(1).take(6)
                                .joinToString(" | ") { it.className.substringAfterLast('.') + "." + it.methodName }
                            HLog.e("$TAG 拦截虚拟分组会话聊天页: talker=$talker callers=$callers")
                            runCatching { activity.finish() }
                        }
                    })
                } ?: false
        } else {
            false
        }
        if (!virtualChatBlocked) {
            HLog.e("$TAG 虚拟分组会话聊天页拦截 Hook 安装失败")
        }
        // 根因收口：从分组页退出时，微信会让 LauncherUI“回到父会话”，而父会话是我们塞进去的
        // 虚拟 talker（wxid_hchat_group_*）。它没有真实会话数据，于是 LauncherUI 挂出一张空白
        // 聊天页（“对方还不是你的朋友 / N 条新消息”），并把这个会话行标成“当前打开”。
        // 在入口处直接吞掉对虚拟 talker 的 startChatting，空白页根本不会创建，也就没有
        // 返回时的闪烁和残留高亮。
        runCatching {
            val launcherClass = KavaReflector.loadClass(
                "com.tencent.mm.ui.LauncherUI",
                context.hostClassLoader()
            ) ?: return@runCatching
            val candidates = launcherClass.declaredMethods
                .filter { it.name == "startChatting" }
                .onEach { runCatching { KavaReflector.accessible(it) } }
            if (candidates.isEmpty()) {
                HLog.e("$TAG 未找到 LauncherUI.startChatting，空白聊天页仍可能闪现")
                return@runCatching
            }
            candidates.forEach { method ->
                hook(method, object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val args = param.args ?: return
                        val talker = args.filterIsInstance<Intent>()
                            .flatMap { listOf(CHAT_USER_EXTRA, CONTACT_USER_EXTRA).map(it::getStringExtra) }
                            .firstOrNull()
                            ?: args.filterIsInstance<String>().firstOrNull()
                            ?: return
                        if (!isVirtualTalker(talker)) {
                            // 真实会话：进入前把退出分组页时被隐藏的聊天层恢复回来，
                            // 否则 LauncherUI 上打开的任何聊天都会落在一层 GONE 里。
                            prepareRealConversation(param.thisObject as? Activity)
                            return
                        }
                        HLog.e(
                            "$TAG 拦截 LauncherUI 打开虚拟分组会话: talker=$talker " +
                                "method=${method.name}/${method.parameterTypes.size}"
                        )
                        clearPendingChatTarget(param.thisObject as? Activity)
                        param.setResult(null)
                    }
                })
            }
        }.onFailure {
            HLog.e("$TAG startChatting 拦截安装失败: ${it.message}")
        }
        // 微信退出“折叠聊天”页时会通过通用入口“回到父会话”。我们的父会话是虚拟分组 talker，
        // 微信因此会进入一个空白聊天页（实测是 LauncherUI 内嵌的聊天视图，不是独立 ChattingUI），
        // 于是用户要按两次返回。这里在“打开聊天”的通用入口上把虚拟 talker 拦掉。
        val virtualChatStartBlocked = runCatching {
            val dexFinder = context.dexFinder()
            dexFinder.resolveChatPageApi()
            val method = dexFinder.chatPageStartMethod
            if (method == null) {
                false
            } else {
                KavaReflector.accessible(method)
                hook(method, object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        val talker = param.args?.firstOrNull { it is String } as? String
                            ?: return
                        if (!isVirtualTalker(talker)) {
                            cancelPendingGroupExit()
                            return
                        }
                        HLog.e(
                            "$TAG 拦截打开虚拟分组会话聊天的请求: talker=$talker",
                            RuntimeException("blockVirtualGroupChat")
                        )
                        clearPendingChatTarget(param.thisObject as? Activity)
                        when (method.returnType) {
                            Void.TYPE -> param.setResult(null)
                            Integer.TYPE -> param.result = 0
                            java.lang.Long.TYPE -> param.result = 0L
                            java.lang.Boolean.TYPE -> param.result = false
                            else -> param.result = null
                        }
                    }
                })
            }
        }.getOrDefault(false)
        if (!virtualChatStartBlocked) {
            HLog.e("$TAG 虚拟分组会话聊天入口拦截 Hook 安装失败")
        }

        val lifecycleContextInstalled = listOf("onPause", "onResume").all { name ->
            val method = KavaReflector.findDeclaredMethod(fragmentClass, name) ?: return@all false
            hook(method, object : XC_MethodHook() {
                override fun beforeHookedMethod(param: MethodHookParam) {
                    nativeGroupPageParent.remove()
                    nativeGroupTalker(param.thisObject)?.let(nativeGroupPageParent::set)
                }

                override fun afterHookedMethod(param: MethodHookParam) {
                    try {
                        if (name == "onResume") {
                            // A read update can happen while the child chat is open and
                            // may finish outside the group page lifecycle callback.
                            syncAsync(context.hostContext())
                            updateNativeGroupUnread(param.thisObject)
                            updateNativeGroupTitle(param.thisObject, context.hostContext())
                            // 只有列表还在前台时才隐藏预建聊天层：用户点开分组内会话之后，同一层
                            // ChattingUILayout 就是真实聊天页，此时再 GONE 会把聊天页一起藏掉。
                            if (nativeGroupListShown(param.thisObject)) {
                                hideChattingLayer(
                                    (KavaReflector.invokeMethod(param.thisObject, "getActivity")
                                        ?: KavaReflector.invokeMethod(param.thisObject, "thisActivity")) as? Activity
                                )
                            }
                        }
                    } finally {
                        nativeGroupPageParent.remove()
                    }
                }
            })
        }
        if (!parentExtraInstalled || !lifecycleInstalled || !lifecycleContextInstalled) {
            HLog.e("$TAG 微信原生分组页面 Hook 安装不完整: fragment=$NATIVE_GROUP_FRAGMENT")
        }
        return parentExtraInstalled && lifecycleInstalled && lifecycleContextInstalled
    }

    /**
     * 判断当前视图里是否已经有聊天页。
     *
     * 注意：不能按类名里是否有 “Chatting” 来判断——微信首页的 LauncherUI 视图树里本来就挂着
     * `com.tencent.mm.ui.tools.TestTimeForChatting`（框架自带的计时辅助 View），按类名判断会恒为真。
     * 实测首页整棵 LauncherUI 视图树没有任何 EditText，而聊天页必定有一个输入框，因此只认 EditText。
     */
    private fun hasChattingView(view: View?): Boolean {
        return findChattingEditText(view) != null
    }

    /** 找到聊天页的输入框（首页会话列表没有 EditText，这是唯一可靠的判据）。 */
    private fun findViewBySimpleClass(view: View?, simpleName: String): View? {
        val target = view ?: return null
        if (target.javaClass.simpleName == simpleName) return target
        if (target is ViewGroup) {
            for (index in 0 until target.childCount) {
                findViewBySimpleClass(target.getChildAt(index), simpleName)?.let { return it }
            }
        }
        return null
    }

    /**
     * 隐藏分组页里预建的父会话聊天层。
     *
     * 微信的“折叠的群聊”页（ConvBoxServiceConversationUI）继承自 BaseConversationUI，打开时会在
     * 空闲阶段（queueIdle → ChattingUIProxy.onInit）把父会话的聊天容器 ChattingUILayout 一起建好。
     * 我们的父会话是虚拟 talker，这个容器就是用户看到的“空白聊天页 / 对方还不是你的朋友”。
     * 它平时被分组列表盖住，只有在退出分组页的那一帧会露出来。直接 GONE 掉，退出时就不会闪。
     */
    private fun hideChattingLayer(activity: Activity?): Boolean {
        val target = activity ?: return false
        if (target in realChatActivities || target.isFinishing || target.isDestroyed) return false
        val decor = target.window?.decorView ?: return false
        val layer = findViewBySimpleClass(decor, "ChattingUILayout") ?: return false
        if (layer.visibility == View.GONE) return true
        return runCatching {
            layer.visibility = View.GONE
            HLog.e("$TAG 已隐藏分组页内预建的空白聊天层: ${target.javaClass.simpleName}")
            true
        }.getOrDefault(false)
    }

    /**
     * 把 [hideChattingLayer] 隐藏掉的聊天层恢复可见。
     *
     * 分组页（ConvBoxServiceConversationUI）用**同一层** [ChattingUILayout] 渲染“用户点开的会话”。
     * 页面打开时我们把这一层 GONE 掉防空白页闪烁，于是之后点任何群聊，微信把聊天页画进这一层也
     * 是不可见的——表现就是“分组内的群聊点击进不去聊天界面”（真机 2026-11-27 日志：进入分组页
     * 后固定出现两条 “已隐藏分组页内预建的空白聊天层: ConvBoxServiceConversationUI”）。
     * 所以在真正要打开子会话之前，先把它恢复回来。
     */
    private fun showChattingLayer(activity: Activity?): Boolean {
        val decor = activity?.window?.decorView ?: return false
        val layer = findViewBySimpleClass(decor, "ChattingUILayout") ?: return false
        if (layer.visibility == View.VISIBLE) return true
        return runCatching {
            layer.visibility = View.VISIBLE
            HLog.i("$TAG 点开分组内会话，恢复聊天层可见性: ${activity.javaClass.simpleName}")
            true
        }.getOrDefault(false)
    }

    /** 分组页的会话列表是否还显示在前台（用来区分“还在列表”与“用户已经点开某个会话”）。 */
    private fun nativeGroupListShown(fragment: Any?): Boolean {
        val target = fragment ?: return false
        val list = KavaReflector.readField(target, "appbrandMessageLV") as? View ?: return false
        return list.isShown
    }

    private fun findChattingEditText(view: View?): android.widget.EditText? {
        val target = view ?: return null
        if (target is android.widget.EditText) {
            // isShown 会沿祖先链检查可见性：仅看自身 visibility 会把“容器被隐藏/尚未挂上”的
            // 输入框也算进来（实测把父容器设为 GONE 后，子 View 的 visibility 仍是 VISIBLE）。
            return if (target.visibility == View.VISIBLE && target.isShown) target else null
        }
        if (target is ViewGroup) {
            for (index in 0 until target.childCount) {
                val found = findChattingEditText(target.getChildAt(index))
                if (found != null) return found
            }
        }
        return null
    }

    /** 诊断用：打印一个 View 的祖先链（类名 + 资源 id），用来确定聊天页的容器类。 */
    /** 已经在运行时 hook 过的点击监听类，避免每次 onResume 重复 hook。 */
    private val homeClickHookedClasses: MutableSet<Class<*>> =
        java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap<Class<*>, Boolean>())

    /**
     * 微信的 BaseConversationUI 会在空闲时（queueIdle → ChattingUIProxy.onInit）预热内嵌聊天页，
     * talker 取自宿主 Activity 的 intent（Chat_User / Contact_User）。我们把点击吞掉之后如果
     * 不清掉它，预热仍会拿着虚拟 talker 建出一张空白聊天页：退出分组页时闪一下，同时把该会话
     * 行标成“正在打开”（标题栏高亮）。所以吞掉点击的同时把宿主 intent 里的 talker 清掉。
     */
    private fun clearPendingChatTarget(activity: Activity?) {
        val target = activity ?: return
        runCatching {
            val intent = target.intent ?: return@runCatching
            var cleared = false
            if (intent.getStringExtra(CHAT_USER_EXTRA)?.let(::isVirtualTalker) == true) {
                intent.removeExtra(CHAT_USER_EXTRA)
                cleared = true
            }
            if (intent.getStringExtra(CONTACT_USER_EXTRA)?.let(::isVirtualTalker) == true) {
                intent.removeExtra(CONTACT_USER_EXTRA)
                cleared = true
            }
            if (cleared) {
                HLog.e("$TAG 已清除宿主 intent 中的虚拟 talker，避免预热出空白聊天页")
            }
        }
    }

    private fun findConversationList(root: View?): AbsListView? {
        if (root == null) return null
        if (root is AbsListView && (root.adapter?.count ?: 0) > 0) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                findConversationList(root.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    /**
     * 首页会话列表点击的“运行时”拦截。
     *
     * 原来靠 DexKit 字符串锚点定位微信的 ConversationClickListener，一旦锚点失配就装不上，
     * 于是点虚拟分组行会先走微信的“打开聊天”，在 LauncherUI 里预建出内嵌聊天视图——退出分组页
     * 时就会闪一张空白聊天页，并把那一行标成“正在打开”（标题栏高亮）。
     *
     * 这里不依赖任何字符串：直接从 ListView 取已注册的 OnItemClickListener，hook 它自己的
     * onItemClick，先于微信把虚拟分组行吞掉。
     */
    private fun installHomeListClickHook(activity: Activity) {
        val list = findConversationList(activity.window?.decorView) ?: return
        val listener = runCatching { list.onItemClickListener }.getOrNull() ?: return
        val hookClass = listener.javaClass
        if (!homeClickHookedClasses.add(hookClass)) return
        var target: Class<*>? = hookClass
        while (target != null && target != Any::class.java) {
            val method = target.declaredMethods.firstOrNull {
                it.name == "onItemClick" && it.parameterTypes.size == 4
            }
            if (method != null) {
                runCatching { KavaReflector.accessible(method) }
                hook(method, object : XC_MethodHook() {
                    override fun beforeHookedMethod(param: MethodHookParam) {
                        // 首页列表任意一次点击都顺手补挂一次入口：实测标题栏有时要等交互后才 inflate。
                        runCatching {
                            val clicked = param.args?.getOrNull(1) as? View
                            val clickedActivity = clicked?.let { findActivity(it.context) }
                            if (clickedActivity != null) {
                                ConversationGlobalMenu.ensureTopEntry(clickedActivity)
                            }
                        }
                        val adapter = param.args?.getOrNull(0) as? AdapterView<*> ?: return
                        val view = param.args?.getOrNull(1) as? View ?: return
                        val position = param.args?.getOrNull(2) as? Int ?: return
                        val item = runCatching { adapter.getItemAtPosition(position) }.getOrNull()
                            ?: return
                        val talker = conversationTalkerFromItem(item) ?: return
                        if (!isVirtualTalker(talker)) return
                        val host = findActivity(view.context) ?: return
                        param.setResult(null)
                        HLog.e("$TAG 首页点击虚拟分组行（运行时拦截）: talker=$talker")
                        clearPendingChatTarget(host)
                        main.post {
                            val group = ConversationGroupStore.load(host)
                                .firstOrNull { virtualTalker(it.id) == talker }
                            if (group != null) {
                                showGroup(host, group.id)
                            } else {
                                HLog.e("$TAG 首页点击未找到对应分组: talker=$talker")
                            }
                        }
                    }
                })
                HLog.e("$TAG 首页列表点击拦截已安装: ${hookClass.name}")
                return
            }
            target = target.superclass
        }
        HLog.e("$TAG 首页列表点击拦截安装失败: ${hookClass.name} 没有 onItemClick")
    }

    private fun describeViewChain(view: View?): String {
        val parts = ArrayList<String>()
        var current: View? = view
        var depth = 0
        while (current != null && depth < 14) {
            val name = current.javaClass.name
            val id = current.id
            parts.add(
                if (id == View.NO_ID) name else name + "@0x" + Integer.toHexString(id)
            )
            current = current.parent as? View
            depth++
        }
        return parts.joinToString(" <- ")
    }

    private fun closeVirtualChattingView(activity: Activity, attempt: Int): String {
        // 只走微信自己的 LauncherUI.closeChatting()。
        // 实测：onBackPressed / dispatchKeyEvent 只会让微信“退到后台”（LauncherUI 的默认返回），
        // 平台 OnBackInvokedDispatcher 上没有注册回调（no-callback:0），androidx dispatcher 的
        // 无参方法调用同样会退后台。这些方式一旦失败就会把微信踢到后台，比不动更糟，故全部移除。
        return closeChattingViaLauncher(activity)
    }

    /**
     * 调微信自己的 LauncherUI.closeChatting()。
     *
     * 实测 LauncherUI 上存在 closeChatting / startChatting / moveTaskToBack / onBackPressed：
     * 空白聊天视图不受 onBackPressed 管理（它只会退到后台），而 closeChatting 才是微信内部
     * 关闭内嵌聊天页的入口。签名未知，这里按参数个数从小到大挑一个，参数用默认值填充。
     */
    private fun closeChattingViaLauncher(activity: Activity): String {
        return runCatching {
            val methods = activity.javaClass.declaredMethods
                .filter { it.name == "closeChatting" }
                .sortedBy { it.parameterCount }
            if (methods.isEmpty()) return@runCatching "no-closeChatting"
            var error = ""
            for (method in methods) {
                val outcome = runCatching {
                    method.isAccessible = true
                    val args = arrayOfNulls<Any?>(method.parameterTypes.size)
                    method.parameterTypes.forEachIndexed { index, type ->
                        args[index] = when (type) {
                            java.lang.Boolean.TYPE -> false
                            Integer.TYPE -> 0
                            java.lang.Long.TYPE -> 0L
                            java.lang.Float.TYPE -> 0f
                            java.lang.Double.TYPE -> 0.0
                            else -> null
                        }
                    }
                    method.invoke(activity, *args)
                }
                if (outcome.isSuccess) {
                    return@runCatching "closeChatting/" + method.parameterTypes.size
                }
                error = outcome.exceptionOrNull()?.let { it.cause?.message ?: it.message } ?: "err"
            }
            "closeChatting-fail:" + error
        }.getOrElse { "closeChatting-fail:" + (it.cause?.message ?: it.message) }
    }

    /** 诊断：打印 LauncherUI 上所有和聊天/会话相关的方法签名，用来找“回到会话列表”的入口。 */
    private fun logLauncherChatMethods(context: FeatureContext) {
        runCatching {
            val loader = context.hostClassLoader()
            val launcher = KavaReflector.loadClass("com.tencent.mm.ui.LauncherUI", loader)
                ?: return@runCatching
            val names = launcher.declaredMethods
                .filter {
                    val n = it.name.lowercase()
                    n.contains("chat") || n.contains("conversation") || n.contains("back")
                }
                .map { it.name + "/" + it.parameterTypes.size }
                .distinct()
            val edit = KavaReflector.loadClass("com.tencent.mm.ui.widget.SwipeBackLayout", loader)
            val swipe = edit?.declaredMethods
                ?.filter { m ->
                    val n = m.name.lowercase()
                    n.contains("finish") || n.contains("close") || n.contains("back")
                }
                ?.map { it.name }
                ?.distinct()
            HLog.e(
                "$TAG 诊断 launcherMethods=" + names.joinToString(",") +
                    " swipeBackMethods=" + (swipe?.joinToString(",") ?: "n/a")
            )
        }
    }

    private fun customizeNativeGroupPage(fragment: Any?, context: Context) {
        val target = fragment ?: return
        val talker = nativeGroupTalker(target)
        if (talker == null) return
        val groups = ConversationGroupStore.load(context)
        val group = groups.firstOrNull { virtualTalker(it.id) == talker }
        if (group == null) return
        val adapter = KavaReflector.readField(target, "adapter")
        if (adapter != null) nativeGroupAdapterParents[adapter] = talker
        (KavaReflector.readField(target, "emptyTipTv") as? TextView)
            ?.text = "当前分组没有会话"
        (KavaReflector.readField(target, "appbrandMessageLV") as? AdapterView<*>)
            ?.let { bindNativeGroupLongClick(it, target, context, group.id) }
        val refreshed = adapter != null &&
            KavaReflector.invokeSuccessfully(nativeGroupRefreshMethod, adapter)
        if (adapter != null && !refreshed) {
            HLog.e("$TAG 刷新微信原生分组列表失败: adapter=${adapter.javaClass.name}")
        }
        setNativeGroupTitle(target, talker, group.name, adapter)
        installNativeGroupPageMenu(target, context, group.id)
        if (nativeGroupListShown(target)) {
            hideChattingLayer(
                (KavaReflector.invokeMethod(target, "getActivity")
                    ?: KavaReflector.invokeMethod(target, "thisActivity")) as? Activity
            )
        }
    }

    private fun installNativeGroupPageMenu(fragment: Any, context: Context, groupId: String) {
        val method = KavaReflector.findMethodRecursive(
            fragment.javaClass,
            "addTextOptionMenu",
            Integer.TYPE,
            String::class.java,
            MenuItem.OnMenuItemClickListener::class.java
        )
        val listener = MenuItem.OnMenuItemClickListener {
            val activity = (KavaReflector.invokeMethod(fragment, "getActivity")
                ?: KavaReflector.invokeMethod(fragment, "thisActivity")) as? Activity
            if (activity != null && !activity.isFinishing && !activity.isDestroyed) {
                ConversationGroupMenu.show(activity, groupId) {
                    syncAsync(context)
                    updateNativeGroupTitle(fragment, context)
                    updateNativeGroupUnread(fragment)
                    KavaReflector.readField(fragment, "adapter")?.let { adapter ->
                        KavaReflector.invokeSuccessfully(nativeGroupRefreshMethod, adapter)
                    }
                }
            }
            true
        }
        if (!KavaReflector.invokeSuccessfully(
                method,
                fragment,
                PAGE_MENU_ITEM_ID,
                PAGE_MENU_TITLE,
                listener
            )
        ) {
            HLog.e(
                "$TAG 添加微信原生分组页菜单失败: fragment=${fragment.javaClass.name} " +
                    "method=${method?.toGenericString().orEmpty()}"
            )
        }
    }

    private fun bindNativeGroupLongClick(
        list: AdapterView<*>,
        fragment: Any,
        context: Context,
        groupId: String
    ) {
        val existing = nativeGroupLongClickListeners[list]?.get()
        if (existing != null && list.onItemLongClickListener === existing) return
        val original = list.onItemLongClickListener
        val binding = NativeGroupLongClickBinding(original, AdapterView.OnItemLongClickListener { parent, view, position, id ->
            if (!runtimeActive) {
                return@OnItemLongClickListener original?.onItemLongClick(parent, view, position, id) ?: false
            }
            val item = runCatching { parent.getItemAtPosition(position) }.getOrNull()
            val talker = item?.let(::conversationTalkerFromItem)
            if (!isVirtualTalker(talker)) {
                val activity = findActivity(view.context)
                    ?: return@OnItemLongClickListener false
                nativeGroupLongClickTarget.set(
                    NativeGroupLongClickTarget(activity, talker.orEmpty(), groupId, fragment)
                )
                return@OnItemLongClickListener try {
                    original?.onItemLongClick(parent, view, position, id) ?: false
                } finally {
                    nativeGroupLongClickTarget.remove()
                }
            }
            val activity = findActivity(view.context) ?: return@OnItemLongClickListener false
            main.post {
                if (!activity.isFinishing && !activity.isDestroyed) {
                    ConversationGroupQuickDialog.show(
                        activity = activity,
                        talker = talker.orEmpty(),
                        onChanged = {
                            syncAsync(activity)
                            refreshNativeGroupFragment(fragment, context)
                        }
                    )
                }
            }
            true
        })
        list.onItemLongClickListener = binding
        nativeGroupLongClickListeners[list] = WeakReference(binding)
    }

    private fun clearNativeGroupLongClickListeners() {
        val bindings = synchronized(nativeGroupLongClickListeners) {
            nativeGroupLongClickListeners.map { WeakReference(it.key) to it.value }
                .also { nativeGroupLongClickListeners.clear() }
        }
        val restore = {
            bindings.forEach { (listRef, bindingRef) ->
                val list = listRef.get()
                val binding = bindingRef.get()
                if (list != null && binding != null && list.onItemLongClickListener === binding) {
                    list.onItemLongClickListener = binding.original
                }
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) restore() else main.post(restore)
    }

    private class NativeGroupLongClickBinding(
        val original: AdapterView.OnItemLongClickListener?,
        private val callback: AdapterView.OnItemLongClickListener
    ) : AdapterView.OnItemLongClickListener {
        override fun onItemLongClick(parent: AdapterView<*>, view: View, position: Int, id: Long): Boolean =
            callback.onItemLongClick(parent, view, position, id)
    }

    private fun appendNativeGroupChildMenu(param: XC_MethodHook.MethodHookParam) {
        val target = nativeGroupLongClickTarget.get() ?: return
        if (target.talker.isBlank() || isVirtualTalker(target.talker)) return
        val menu = param.args?.getOrNull(0) as? ContextMenu ?: return
        val activity = target.activity.get() ?: return
        val group = ConversationGroupStore.load(activity)
            .firstOrNull { it.id == target.groupId }
            ?: return
        menu.removeItem(CHILD_MENU_REMOVE_ID)
        menu.removeItem(CHILD_MENU_MOVE_ID)
        menu.removeItem(CHILD_MENU_PIN_ID)
        menu.removeItem(CHILD_MENU_BOTTOM_ID)
        if (target.talker in group.conversationIds) {
            val removeItem = menu.add(0, CHILD_MENU_REMOVE_ID, menu.size(), "移出")
            val moveItem = menu.add(0, CHILD_MENU_MOVE_ID, menu.size(), "移至")
            val pinned = target.talker in group.pinnedConversationIds
            val bottom = target.talker in group.bottomConversationIds
            val pinItem = menu.add(
                0,
                CHILD_MENU_PIN_ID,
                menu.size(),
                if (pinned) "取消置顶" else "置顶聊天"
            )
            val bottomItem = menu.add(
                0,
                CHILD_MENU_BOTTOM_ID,
                menu.size(),
                if (bottom) "取消置底" else "置底聊天"
            )
            nativeGroupMenuBindings[removeItem] = NativeGroupMenuTarget(
                target,
                NativeGroupMenuAction.REMOVE
            )
            nativeGroupMenuBindings[moveItem] = NativeGroupMenuTarget(
                target,
                NativeGroupMenuAction.MOVE
            )
            nativeGroupMenuBindings[pinItem] = NativeGroupMenuTarget(
                target,
                if (pinned) NativeGroupMenuAction.UNPIN else NativeGroupMenuAction.PIN
            )
            nativeGroupMenuBindings[bottomItem] = NativeGroupMenuTarget(
                target,
                if (bottom) NativeGroupMenuAction.UNBOTTOM else NativeGroupMenuAction.BOTTOM
            )
        }
        val extensionTarget = ConversationMenuExtensionTarget(activity, target.talker)
        ConversationMenuExtensionRegistry.visibleItems(extensionTarget).forEach { extension ->
            menu.removeItem(extension.itemId)
            val item = menu.add(0, extension.itemId, menu.size(), extension.title)
            nativeGroupMenuBindings[item] = NativeGroupMenuTarget(
                target = target,
                action = NativeGroupMenuAction.EXTENSION,
                extensionItemId = extension.itemId
            )
        }
    }

    private fun handleNativeGroupChildMenuClick(param: XC_MethodHook.MethodHookParam) {
        val item = param.args?.getOrNull(0) as? MenuItem ?: return
        val binding = nativeGroupMenuBindings.remove(item) ?: return
        param.setResult(null)
        main.post {
            val target = binding.target
            val activity = target.activity.get() ?: return@post
            val fragment = target.fragment.get() ?: return@post
            if (activity.isFinishing || activity.isDestroyed) return@post
            when (binding.action) {
                NativeGroupMenuAction.REMOVE -> {
                    val success = ConversationGroupStore.setConversationGroup(
                        activity,
                        target.talker,
                        null
                    )
                    Toast.makeText(
                        activity.applicationContext,
                        if (success) "已移出当前分组" else "移出会话失败",
                        Toast.LENGTH_SHORT
                    ).show()
                    if (success) {
                        syncAsync(activity)
                        refreshNativeGroupFragment(fragment, activity)
                    }
                }
                NativeGroupMenuAction.MOVE -> ConversationGroupQuickDialog.show(
                    activity = activity,
                    talker = target.talker,
                    onChanged = {
                        syncAsync(activity)
                        refreshNativeGroupFragment(fragment, activity)
                    }
                )
                NativeGroupMenuAction.PIN,
                NativeGroupMenuAction.UNPIN -> {
                    val pin = binding.action == NativeGroupMenuAction.PIN
                    val success = ConversationGroupStore.setConversationPinned(
                        activity,
                        target.groupId,
                        target.talker,
                        pin
                    )
                    Toast.makeText(
                        activity.applicationContext,
                        when {
                            !success -> "更新分组置顶失败"
                            pin -> "已在当前分组置顶"
                            else -> "已取消当前分组置顶"
                        },
                        Toast.LENGTH_SHORT
                    ).show()
                    if (success) refreshNativeGroupFragment(fragment, activity)
                }
                NativeGroupMenuAction.BOTTOM,
                NativeGroupMenuAction.UNBOTTOM -> {
                    val bottom = binding.action == NativeGroupMenuAction.BOTTOM
                    val success = ConversationGroupStore.setConversationBottom(
                        activity,
                        target.groupId,
                        target.talker,
                        bottom
                    )
                    Toast.makeText(
                        activity.applicationContext,
                        when {
                            !success -> "更新分组置底失败"
                            bottom -> "已在当前分组置底"
                            else -> "已取消当前分组置底"
                        },
                        Toast.LENGTH_SHORT
                    ).show()
                    if (success) refreshNativeGroupFragment(fragment, activity)
                }
                NativeGroupMenuAction.EXTENSION -> {
                    binding.extensionItemId?.let { itemId ->
                        ConversationMenuExtensionRegistry.perform(
                            itemId,
                            ConversationMenuExtensionTarget(activity, target.talker)
                        )
                    }
                }
            }
        }
    }

    private fun refreshNativeGroupFragment(fragment: Any, context: Context) {
        val adapter = KavaReflector.readField(fragment, "adapter") ?: return
        nativeGroupTalker(fragment)?.let { nativeGroupAdapterParents[adapter] = it }
        if (!KavaReflector.invokeSuccessfully(nativeGroupRefreshMethod, adapter)) {
            HLog.e("$TAG 刷新微信原生分组列表失败: adapter=${adapter.javaClass.name}")
        }
        updateNativeGroupTitle(fragment, context)
        updateNativeGroupUnread(fragment)
    }

    private fun projectedOfficialSnapshot(context: Context): EffectiveConversationSnapshot? {
        if (!ConversationGroupStore.isEnabled(context)) return null
        val snapshot = effectiveConversationSnapshot ?: return null
        return snapshot.takeIf {
            it.account == ConversationGroupStore.accountKey() &&
                it.groups == ConversationGroupStore.load(context)
        }
    }

    private fun filterProjectedOfficialRows(context: Context, cursor: Cursor): Cursor {
        if (ConversationGroupHomeProjection.hasTabFilterInQuery()) return cursor
        val snapshot = projectedOfficialSnapshot(context) ?: return cursor
        return runCatching {
            ConversationGroupOfficialCursor.filter(cursor, snapshot.hiddenHomeIds)
        }.onFailure { HLog.e("$TAG 过滤首页公众号分组投影失败", it) }.getOrDefault(cursor)
    }

    private fun mergeProjectedOfficialRows(
        context: Context,
        parentTalker: String,
        cursor: Cursor,
        excluded: Set<String>,
        limit: Int
    ): Cursor {
        val snapshot = projectedOfficialSnapshot(context) ?: return cursor
        val group = snapshot.groups.firstOrNull { virtualTalker(it.id) == parentTalker } ?: return cursor
        val ids = snapshot.conversationIds[group.id].orEmpty()
            .filter { it in snapshot.projectedOfficialIds && it !in excluded }
        if (ids.isEmpty()) return cursor
        val database = WeChatApis.database() ?: return cursor
        val extras = arrayListOf<Cursor>()
        return try {
            ids.distinct().chunked(400).forEach { chunk ->
                val placeholders = List(chunk.size) { "?" }.joinToString(",")
                extras += database.rawQuery(
                    "SELECT * FROM rconversation WHERE username IN ($placeholders) " +
                        "ORDER BY flag DESC, conversationTime DESC",
                    chunk.toTypedArray()
                ) ?: throw IllegalStateException("读取分组公众号会话失败")
            }
            if (snapshot.account != ConversationGroupStore.accountKey()) {
                throw IllegalStateException("查询公众号期间账号已切换")
            }
            ConversationGroupOfficialCursor.merge(cursor, extras, limit)
        } catch (error: Throwable) {
            extras.forEach { runCatching { it.close() } }
            HLog.e("$TAG 补入分组公众号会话失败", error)
            cursor
        }
    }

    private fun refreshProjectedOfficialGroups(context: Context, account: String, parentTalkers: Set<String>) {
        if (parentTalkers.isEmpty()) return
        main.post {
            if (account != ConversationGroupStore.accountKey() ||
                !ConversationGroupStore.isEnabled(context)
            ) return@post
            val adapters = synchronized(nativeGroupAdapterParents) {
                nativeGroupAdapterParents.filterValues { it in parentTalkers }.keys.toList()
            }
            adapters.forEach { adapter ->
                if (!KavaReflector.invokeSuccessfully(nativeGroupRefreshMethod, adapter)) {
                    HLog.e("$TAG 刷新公众号分组列表失败: ${adapter.javaClass.name}")
                }
            }
        }
    }

    private fun reorderNativeGroupCursor(
        context: Context,
        parentTalker: String,
        cursor: Cursor
    ): Cursor {
        val groups = ConversationGroupStore.load(context)
        val parent = groups.firstOrNull { virtualTalker(it.id) == parentTalker }
        val pinned = parent?.pinnedConversationIds.orEmpty()
        val bottom = parent?.bottomConversationIds.orEmpty()
        val conversationOrder = parent?.conversationOrderIds.orEmpty()
        if (cursor.count <= 0) return cursor
        val usernameIndex = cursor.getColumnIndex("username")
        if (usernameIndex < 0) return cursor
        val flagIndex = cursor.getColumnIndex("flag")
        val pinnedRanks = pinned.withIndex().associate { (index, talker) -> talker to index }
        val bottomRanks = bottom.withIndex().associate { (index, talker) -> talker to index }
        val customRanks = conversationOrder.withIndex().associate { (index, talker) -> talker to index }
        val columns = cursor.columnNames
        val rows = arrayListOf<Triple<Int, Int, Array<Any?>>>()
        var originalIndex = 0
        while (cursor.moveToNext()) {
            val row = Array<Any?>(columns.size) { column -> cursorValue(cursor, column) }
            val talker = row[usernameIndex]?.toString().orEmpty()
            if (flagIndex >= 0) {
                val originalFlag = (row[flagIndex] as? Number)?.toLong() ?: 0L
                row[flagIndex] = if (talker in pinnedRanks) {
                    originalFlag or CONVERSATION_TOP_FLAG
                } else {
                    originalFlag and CONVERSATION_TOP_FLAG.inv()
                }
            }
            val section = when (talker) {
                in pinnedRanks -> 0
                in bottomRanks -> 2
                else -> 1
            }
            val rank = if (customRanks.isNotEmpty()) {
                customRanks[talker] ?: customRanks.size + originalIndex
            } else {
                when (section) {
                    0 -> pinnedRanks[talker] ?: originalIndex
                    2 -> bottomRanks[talker] ?: originalIndex
                    else -> originalIndex
                }
            }
            rows += Triple(section, rank, row)
            originalIndex++
        }
        runCatching { cursor.close() }
        val orderedRows = if (customRanks.isEmpty()) {
            rows.sortedWith(
                compareBy<Triple<Int, Int, Array<Any?>>> { it.first }.thenBy { it.second }
            )
        } else {
            (0..2).flatMap { section ->
                val sectionRows = rows.filter { it.first == section }
                val orderedConversations = sectionRows
                    .filterNot { row ->
                        isVirtualTalker(row.third[usernameIndex]?.toString())
                    }
                    .sortedBy { it.second }
                    .iterator()
                sectionRows.map { row ->
                    if (isVirtualTalker(row.third[usernameIndex]?.toString())) {
                        row
                    } else {
                        orderedConversations.next()
                    }
                }
            }
        }
        val reordered = MatrixCursor(columns, rows.size).apply {
            orderedRows.forEach { addRow(it.third) }
        }
        val childGroups = parent?.let { target -> groups.filter { it.parentId == target.id } }.orEmpty()
        return reorderVirtualGroupRows(reordered, childGroups)
    }

    private fun reorderVirtualGroupRows(
        cursor: Cursor,
        siblings: List<ConversationGroup>
    ): Cursor {
        if (cursor.count <= 1 || siblings.size <= 1) return cursor
        val ranks = siblings
            .sortedWith(compareByDescending<ConversationGroup> { it.pinned }.thenBy { it.order })
            .mapIndexed { index, group -> virtualTalker(group.id) to index }
            .toMap()
        val usernameIndex = cursor.getColumnIndex("username")
        if (usernameIndex < 0) return cursor
        val columns = cursor.columnNames
        val rows = arrayListOf<Array<Any?>>()
        val groupPositions = arrayListOf<Int>()
        while (cursor.moveToNext()) {
            val row = Array<Any?>(columns.size) { column -> cursorValue(cursor, column) }
            val talker = row[usernameIndex]?.toString().orEmpty()
            if (talker in ranks) groupPositions += rows.size
            rows += row
        }
        if (groupPositions.size <= 1) {
            cursor.moveToPosition(-1)
            return cursor
        }
        val orderedGroups = groupPositions
            .map(rows::get)
            .sortedBy { row -> ranks[row[usernameIndex]?.toString().orEmpty()] ?: Int.MAX_VALUE }
        groupPositions.forEachIndexed { index, position -> rows[position] = orderedGroups[index] }
        runCatching { cursor.close() }
        return MatrixCursor(columns, rows.size).apply { rows.forEach { addRow(it) } }
    }

    private fun flattenShareRecentCursor(
        rootCursor: Cursor,
        expandedCursor: Cursor?,
        groupedIds: Set<String>
    ): Cursor {
        val usernameIndex = rootCursor.getColumnIndex("username")
        if (usernameIndex < 0) {
            expandedCursor?.let { runCatching { it.close() } }
            return rootCursor
        }
        val rootTalkers = linkedSetOf<String>()
        while (rootCursor.moveToNext()) {
            rootCursor.getString(usernameIndex)
                ?.takeIf { it.isNotBlank() && !isVirtualTalker(it) }
                ?.let(rootTalkers::add)
        }
        val source = expandedCursor ?: rootCursor
        source.moveToPosition(-1)
        val sourceUsernameIndex = source.getColumnIndex("username")
        if (sourceUsernameIndex < 0) {
            rootCursor.moveToPosition(-1)
            expandedCursor?.let { runCatching { it.close() } }
            return rootCursor
        }
        val allowedTalkers = rootTalkers + groupedIds
        val columns = source.columnNames
        val rows = arrayListOf<Array<Any?>>()
        while (source.moveToNext()) {
            val talker = source.getString(sourceUsernameIndex).orEmpty()
            if (!isVirtualTalker(talker) && talker in allowedTalkers) {
                rows += Array(columns.size) { column -> cursorValue(source, column) }
            }
        }
        if (source !== rootCursor) runCatching { source.close() }
        runCatching { rootCursor.close() }
        return MatrixCursor(columns, rows.size).apply { rows.forEach { addRow(it) } }
    }

    private fun shareGroupedConversationIds(context: Context): Set<String> {
        val groups = ConversationGroupStore.load(context)
        val effective = effectiveConversationIdsForPicker(groups)
        val configured = groups.asSequence()
            .flatMap { group -> (effective[group.id] ?: group.conversationIds).asSequence() }
            .filter { it.isNotBlank() && !isVirtualTalker(it) }
            .toSet()
        val persisted = WeChatApis.database()?.query(
            "SELECT username FROM rconversation WHERE parentRef LIKE ?",
            arrayOf("$VIRTUAL_PREFIX%")
        ).orEmpty().asSequence()
            .map { row -> value(row, "username") }
            .filter { it.isNotBlank() && !isVirtualTalker(it) }
            .toSet()
        return persisted + configured
    }

    private fun expandShareRecentQuery(
        method: Method,
        param: XC_MethodHook.MethodHookParam,
        parentArgumentIndex: Int,
        groupedIds: Set<String>,
        candidateListArgumentIndex: Int? = null
    ): Cursor? {
        if (groupedIds.isEmpty()) return null
        val args = param.args?.copyOf() ?: return null
        if (parentArgumentIndex !in args.indices || args[parentArgumentIndex] != null) return null
        if (candidateListArgumentIndex != null) {
            val candidates = args.getOrNull(candidateListArgumentIndex) as? List<*> ?: return null
            args[candidateListArgumentIndex] = candidates
                .asSequence()
                .filterIsInstance<String>()
                .plus(groupedIds.asSequence())
                .distinct()
                .toList()
        }
        args[parentArgumentIndex] = ""
        expandingShareRecentQuery.set(true)
        return try {
            KavaReflector.invokeOrThrow(method, param.thisObject, *args) as? Cursor
        } catch (throwable: Throwable) {
            logShareRecentExpandFailure(throwable)
            null
        } finally {
            expandingShareRecentQuery.remove()
        }
    }

    private fun enterShareRecentQuery() {
        shareRecentQueryDepth.set((shareRecentQueryDepth.get() ?: 0) + 1)
    }

    private fun leaveShareRecentQuery() {
        val depth = shareRecentQueryDepth.get() ?: return
        if (depth <= 1) shareRecentQueryDepth.remove() else shareRecentQueryDepth.set(depth - 1)
    }

    private fun isShareRecentQuery(): Boolean = (shareRecentQueryDepth.get() ?: 0) > 0

    private fun isExpandingShareRecentQuery(): Boolean = expandingShareRecentQuery.get() == true

    private fun logShareRecentExpandFailure(throwable: Throwable) {
        val now = SystemClock.elapsedRealtime()
        while (true) {
            val previous = shareRecentErrorLogAt.get()
            if (previous != 0L && now - previous < SHARE_RECENT_ERROR_LOG_COOLDOWN_MS) return
            if (shareRecentErrorLogAt.compareAndSet(previous, now)) break
        }
        HLog.e("$TAG 展开分享最近会话查询失败: ${throwable.message}", throwable)
    }

    private fun cursorValue(cursor: Cursor, column: Int): Any? {
        return when (cursor.getType(column)) {
            Cursor.FIELD_TYPE_NULL -> null
            Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(column)
            Cursor.FIELD_TYPE_FLOAT -> cursor.getDouble(column)
            Cursor.FIELD_TYPE_BLOB -> cursor.getBlob(column)
            else -> cursor.getString(column)
        }
    }

    private fun updateNativeGroupTitle(fragment: Any?, context: Context) {
        val target = fragment ?: return
        val talker = nativeGroupTalker(target) ?: return
        val groupName = ConversationGroupStore.load(context)
            .firstOrNull { virtualTalker(it.id) == talker }
            ?.name ?: return
        setNativeGroupTitle(target, talker, groupName, KavaReflector.readField(target, "adapter"))
    }

    private fun setNativeGroupTitle(target: Any, talker: String, groupName: String, adapter: Any?) {
        val count = (adapter as? Adapter)?.count
        val title = count?.let { "$groupName ($it)" } ?: groupName
        val titleMethod = KavaReflector.findMethodRecursive(
            target.javaClass,
            "setMMTitle",
            String::class.java
        )
        if (!KavaReflector.invokeSuccessfully(titleMethod, target, title)) {
            HLog.e("$TAG 设置微信原生分组页标题失败: talker=$talker title=$title")
        }
    }

    private fun updateNativeGroupUnread(fragment: Any?) {
        val target = fragment ?: return
        val talker = nativeGroupTalker(target) ?: return
        val unread = WeChatApis.database()?.queryFirstString(
            "SELECT IFNULL(unReadCount,0) AS unReadCount FROM rconversation " +
                "WHERE username=? LIMIT 1",
            arrayOf(talker),
            "unReadCount"
        )?.toIntOrNull()?.coerceAtLeast(0) ?: return
        val method = KavaReflector.findCompatibleMethod(
            target.javaClass,
            "setUnread",
            unread,
            true
        )
        if (!KavaReflector.invokeSuccessfully(method, target, unread, true)) {
            HLog.e("$TAG 同步微信原生分组页未读数失败: talker=$talker unread=$unread")
        }
    }

    private fun isVirtualGroupFragment(fragment: Any?): Boolean {
        return nativeGroupTalker(fragment) != null
    }

    private fun nativeGroupTalker(fragment: Any?): String? {
        if (fragment == null) return null
        val getterValue = KavaReflector.invokeMethod(fragment, "getUserName") as? String
        if (isVirtualTalker(getterValue)) return getterValue
        val fieldValue = KavaReflector.readField(fragment, "superUsername") as? String
        return fieldValue?.takeIf(::isVirtualTalker)
    }

    private fun openNativeGroupConversation(fragment: Any, talker: String): Boolean {
        val ui = KavaReflector.readField(fragment, "ui") ?: return false
        val bundle = Bundle().apply { putBoolean("finish_direct", false) }
        val method = KavaReflector.findCompatibleMethod(
            ui.javaClass,
            "startChatting",
            talker,
            bundle,
            true
        )
        return KavaReflector.invokeSuccessfully(method, ui, talker, bundle, true)
    }

    private fun nativeGroupFragmentFromListener(listener: Any?): Any? {
        if (listener == null) return null
        var current: Class<*>? = listener.javaClass
        while (current != null && current != Any::class.java) {
            KavaReflector.declaredFields(current).forEach { field ->
                if (field.type.name == NATIVE_GROUP_FRAGMENT) {
                    return KavaReflector.readField(field, listener)
                }
            }
            current = current.superclass
        }
        return null
    }

    private fun snapshot(
        groups: List<ConversationGroup>,
        groupId: String,
        records: Map<String, ConversationRecord>,
        effectiveConversationIds: Map<String, List<String>>
    ): GroupSnapshot {
        val ids = descendantConversationIds(groups, groupId, effectiveConversationIds)
        val groupRecords = ids.mapNotNull(records::get)
        return GroupSnapshot(
            totalConversations = groupRecords.size,
            unreadCount = groupRecords.sumOf { it.unreadCount.coerceAtLeast(0).toLong() }
                .coerceAtMost(Int.MAX_VALUE.toLong())
                .toInt(),
            mutedUnreadCount = groupRecords.sumOf {
                if (it.wechatMuted) it.unreadCount.coerceAtLeast(0).toLong() else 0L
            }.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            latest = groupRecords.maxByOrNull { it.conversationTime }
        )
    }

    internal fun descendantConversationIds(
        groups: List<ConversationGroup>,
        rootId: String,
        effectiveConversationIds: Map<String, List<String>> = emptyMap()
    ): Set<String> {
        val byParent = groups.groupBy { it.parentId }
        val byId = groups.associateBy { it.id }
        val result = linkedSetOf<String>()
        val visited = hashSetOf<String>()
        fun collect(id: String) {
            if (!visited.add(id)) return
            val group = byId[id]
            (effectiveConversationIds[id] ?: group?.conversationIds).orEmpty()
                .forEach { if (it.isNotBlank()) result.add(it) }
            byParent[id].orEmpty().forEach { collect(it.id) }
        }
        collect(rootId)
        return result
    }

    private fun loadRecords(ids: Collection<String>): Map<String, ConversationRecord> {
        if (ids.isEmpty()) return emptyMap()
        val database = WeChatApis.database() ?: throw IllegalStateException("消息数据库不可用，保留现有归属")
        val conversationApi = WeChatApis.conversations()
        val result = linkedMapOf<String, ConversationRecord>()
        ids.filter { it.isNotBlank() }.distinct().chunked(400).forEach { chunk ->
            val placeholders = List(chunk.size) { "?" }.joinToString(",")
            val cursor = database.rawQuery(
                "SELECT username,unReadCount,unReadMuteCount,status,isSend,conversationTime,content,msgType,flag,digest,digestUser " +
                    "FROM rconversation WHERE username IN ($placeholders)",
                chunk.toTypedArray()
            ) ?: throw IllegalStateException("读取分组会话失败，保留现有归属")
            try {
                while (cursor.moveToNext()) {
                    val row = cursor.columnNames.mapIndexedNotNull { index, column ->
                        cursorValue(cursor, index)?.let { column to it }
                    }.toMap()
                    val username = value(row, "username")
                    if (username.isBlank()) continue
                    if (SecretFriendState.isHiddenNow(username)) continue
                    val unreadCount = intValue(row, "unReadCount").coerceAtLeast(0)
                    val unreadMuteCount = intValue(row, "unReadMuteCount").coerceAtLeast(0)
                    val totalUnreadCount = maxOf(unreadCount, unreadMuteCount)
                    val wechatMuted = if (totalUnreadCount > 0) {
                        runCatching { conversationApi?.getWechatDoNotDisturbState(username) }
                            .getOrNull() ?: (unreadMuteCount > 0)
                    } else {
                        false
                    }
                    val record = ConversationRecord(
                        username = username,
                        unreadCount = totalUnreadCount,
                        wechatMuted = wechatMuted,
                        status = intValue(row, "status"),
                        isSend = intValue(row, "isSend"),
                        conversationTime = longValue(row, "conversationTime"),
                        content = value(row, "content"),
                        messageType = intValue(row, "msgType"),
                        flag = longValue(row, "flag"),
                        digest = value(row, "digest"),
                        digestUser = value(row, "digestUser")
                    )
                    result[record.username] = record
                }
            } finally {
                cursor.close()
            }
        }
        return result
    }

    private data class ConversationParents(
        val parents: Map<String, String>,
        val verifyFlags: Map<String, Int>
    ) {
        fun officialIds(originals: Map<String, String>): Set<String> = parents.keys.filterTo(linkedSetOf()) { talker ->
            ConversationGroupParentPolicy.isOfficial(talker, verifyFlags[talker] ?: 0, parents[talker]) ||
                ConversationGroupParentPolicy.isOfficial(talker, 0, originals[talker])
        }
    }

    private fun loadConversationParents(
        database: com.aeonlab.toolkit.hooks.api.runtime.WeChatDatabaseApi,
        assignedTalkers: Set<String>
    ): ConversationParents {
        val parents = linkedMapOf<String, String>()
        val verifyFlags = linkedMapOf<String, Int>()
        fun read(where: String, args: Array<String>) {
            val cursor = database.rawQuery(
                "SELECT c.username,c.parentRef,r.verifyFlag FROM rconversation c " +
                    "LEFT JOIN rcontact r ON r.username=c.username WHERE $where",
                args
            ) ?: throw IllegalStateException("读取真实会话父级失败，停止分组写入")
            try {
                val username = cursor.getColumnIndexOrThrow("username")
                val parent = cursor.getColumnIndexOrThrow("parentRef")
                val verified = cursor.getColumnIndexOrThrow("verifyFlag")
                while (cursor.moveToNext()) {
                    val talker = cursor.getString(username).orEmpty()
                    if (talker.isBlank() || isVirtualTalker(talker)) continue
                    parents[talker] = cursor.getString(parent).orEmpty()
                    verifyFlags[talker] = if (cursor.isNull(verified)) 0 else cursor.getInt(verified)
                }
            } finally {
                cursor.close()
            }
        }
        read("c.parentRef LIKE ? OR c.parentRef LIKE ?", arrayOf("$PARENT_PREFIX%", "$VIRTUAL_PREFIX%"))
        assignedTalkers.chunked(400).forEach { ids ->
            read("c.username IN (${List(ids.size) { "?" }.joinToString(",")})", ids.toTypedArray())
        }
        return ConversationParents(parents, verifyFlags)
    }

    /** Reads native homepage aggregate membership without changing any parentRef. */
    private fun loadNativeHomeMembers(
        database: com.aeonlab.toolkit.hooks.api.runtime.WeChatDatabaseApi
    ): Map<String, Set<String>>? {
        val nativeParents = ConversationGroupHomeVisibility.nativeParents.toList()
        return runCatching {
            val cursor = database.rawQuery(
                "SELECT username,parentRef FROM rconversation WHERE parentRef IN (?,?,?)",
                nativeParents.toTypedArray()
            ) ?: throw IllegalStateException("读取原生公众号汇总成员失败")
            try {
                val username = cursor.getColumnIndexOrThrow("username")
                val parent = cursor.getColumnIndexOrThrow("parentRef")
                val result = linkedMapOf<String, MutableSet<String>>()
                while (cursor.moveToNext()) {
                    val talker = cursor.getString(username).orEmpty()
                    val parentRef = cursor.getString(parent).orEmpty()
                    if (talker.isNotBlank() && parentRef in ConversationGroupHomeVisibility.nativeParents) {
                        result.getOrPut(parentRef) { linkedSetOf() }.add(talker)
                    }
                }
                result.mapValues { it.value.toSet() }
            } finally {
                cursor.close()
            }
        }.onFailure {
            HLog.e("$TAG 读取原生公众号汇总成员失败", it)
        }.getOrNull()
    }

    private fun applyParentPlan(
        database: com.aeonlab.toolkit.hooks.api.runtime.WeChatDatabaseApi,
        prefs: SharedPreferences,
        account: String,
        plan: ConversationGroupParentPolicy.Plan
    ): Set<String> {
        check(account == ConversationGroupStore.accountKey()) { "账号已切换，停止分组写入" }
        plan.unresolved.forEach { talker ->
            if (rememberParentRestoreFailure("$account|$talker")) {
                HLog.e("$TAG 缺少可信原始父级，保留当前会话归属: talker=$talker")
            }
        }
        // Recovery information must reach disk before any native parent mutation.
        saveOriginalParentRefs(prefs, account, plan.originalParents, forceWrite = plan.updates.isNotEmpty())
        val successful = linkedSetOf<String>()
        plan.updates.entries.groupBy({ it.value }, { it.key }).forEach { (parent, talkers) ->
            talkers.chunked(200).forEach { chunk ->
                check(account == ConversationGroupStore.accountKey()) { "账号已切换，停止分组写入" }
                if (updateParentRefs(database, chunk, parent)) successful.addAll(chunk)
            }
        }
        val remaining = plan.originalParents - successful.intersect(plan.restoring)
        saveOriginalParentRefs(prefs, account, remaining)
        return successful
    }

    private fun rememberParentRestoreFailure(key: String): Boolean {
        val now = System.currentTimeMillis()
        synchronized(parentRestoreFailures) {
            val previous = parentRestoreFailures[key]
            if (previous != null && now - previous < PARENT_FAILURE_HISTORY_TTL_MS) return false
            parentRestoreFailures.remove(key)
            parentRestoreFailures[key] = now
            while (parentRestoreFailures.size > PARENT_FAILURE_HISTORY_MAX) {
                parentRestoreFailures.entries.iterator().let { iterator ->
                    if (iterator.hasNext()) {
                        iterator.next()
                        iterator.remove()
                    }
                }
            }
            return true
        }
    }

    private fun syncDatabase(context: Context, generation: Long) {
        if (!isRuntimeGenerationActive(generation)) return
        val account = ConversationGroupStore.accountKey()
        if (account.isBlank()) return
        val database = WeChatApis.database() ?: return
        val prefs = AeonLabStorage.preferences(context, ConversationGroupStore.PREFS_NAME)
        val originals = loadOriginalParentRefs(prefs, account)
        var groups = ConversationGroupStore.load(context)
        val enabled = ConversationGroupStore.isEnabled(context)
        if (!enabled) {
            synchronized(lifecycleLock) {
                if (!isRuntimeGenerationActive(generation)) return
                effectiveConversationSnapshot = null
            }
            ConversationGroupHomeProjection.refresh()
            val state = loadConversationParents(database, emptySet())
            val official = state.officialIds(originals)
            // 关闭总开关时，所有还挂在模块父级下的会话都必须回到原始父级——目标父级只能是
            // “不属于任何分组”（空表）。这里曾把「当前父级」当成目标父级传进去（自己映射自己），
            // ConversationGroupParentPolicy 于是判定“无需变更”，一个会话都还原不出来。
            // 真机 2026-11-27：25 个会话卡在 wxid_hchat_group_* 下，首页看不到、分组页也点不进。
            val plan = ConversationGroupParentPolicy.plan(
                assigned = emptyMap(),
                current = state.parents,
                protected = official,
                originals = originals
            )
            val restored = applyParentPlan(database, prefs, account, plan)
            HLog.i(
                "$TAG 已关闭聊天分组：待还原 ${plan.restoring.size} 个会话，" +
                    "实际写入 ${restored.size} 个，缺少原始父级 ${plan.unresolved.size} 个"
            )
            // 删虚拟父行之前必须先确认没有任何真实会话还指着它：父行一旦没了，那些会话
            // 既不在分组里也不在根级，会从首页彻底消失（主题支线版踩过这个坑）。
            // 顺序固定为：先还原父级 → 再回查引用 → 最后清理。
            val references = runCatching { loadVirtualRowReferences(database) }
                .onFailure { HLog.e("$TAG 读取残留分组引用失败: ${it.message}", it) }
                .getOrNull()
            when {
                references == null ->
                    HLog.e("$TAG 读取残留引用失败，跳过虚拟分组行清理以免会话丢失")
                references.realTalkers.isNotEmpty() ->
                    HLog.e(
                        "$TAG 仍有 ${references.realTalkers.size} 个会话未还原父级，保留分组行: " +
                            references.realTalkers.take(10)
                    )
                else -> cleanupVirtualRows(database, emptySet())
            }
            // 还原根级是 SQL 直写 NULL，宿主不会替我们发首页通知，这里补一次刷新，
            // 否则会话虽然已经回到首页，界面要等用户摸一下屏幕才重查（真机 2026-11-27）。
            ConversationGroupHomeProjection.refresh()
            return
        }
        val automaticResolution = if (enabled) {
            ConversationGroupAutomaticResolver.resolveForSync(context, groups)
        } else null
        if (!isRuntimeGenerationActive(generation)) return
        val effectiveConversationIds = automaticResolution?.conversationIds
            ?: groups.associate { it.id to it.conversationIds }
        if (enabled && groups.any { it.conversationOrderIds.isNotEmpty() }) {
            groups = ConversationGroupStore.appendMissingConversationOrders(
                context,
                effectiveConversationIds
            )
        }
        val records = if (enabled) loadRecords(effectiveConversationIds.values.flatten()) else emptyMap()
        val activeGroups = if (enabled) {
            groups.mapNotNull { group ->
                val state = snapshot(groups, group.id, records, effectiveConversationIds)
                group.takeIf { state.totalConversations > 0 || it.showEmpty }?.let { it to state }
            }
        } else {
            emptyList()
        }
        if (!isRuntimeGenerationActive(generation)) return
        val virtualRows = ensureVirtualRows(database, activeGroups, generation)
        val insertedGroupIds = virtualRows.readyGroupIds
        val groupById = groups.associateBy { it.id }
        val readyGroupIds = insertedGroupIds.filterTo(linkedSetOf()) { id ->
            var current = groupById[id]
            val visited = hashSetOf<String>()
            while (true) {
                val node = current ?: break
                val parentId = node.parentId ?: break
                if (!visited.add(node.id)) return@filterTo false
                if (parentId !in insertedGroupIds) return@filterTo false
                current = groupById[parentId]
            }
            true
        }
        val assigned = if (enabled) {
            buildMap {
                groups.filter { it.id in readyGroupIds }.forEach { group ->
                    effectiveConversationIds[group.id].orEmpty().forEach { talker ->
                        if (talker.isNotBlank() && records.containsKey(talker)) {
                            put(talker, group.id)
                        }
                    }
                }
            }
        } else {
            emptyMap()
        }
        val parentState = loadConversationParents(database, assigned.keys)
        val officialIds = parentState.officialIds(originals)
        val plan = ConversationGroupParentPolicy.plan(
            assigned = assigned.mapValues { (_, groupId) -> virtualTalker(groupId) },
            current = parentState.parents,
            protected = officialIds,
            originals = originals
        )
        if (!isRuntimeGenerationActive(generation)) return
        val parentUpdatesSucceeded = applyParentPlan(database, prefs, account, plan)
        val successfullyProcessedNewGroups = automaticResolution?.newConversationGroupIds.orEmpty()
            .filterTo(linkedSetOf()) { talker ->
                talker in assigned && talker !in plan.unresolved &&
                    (talker !in plan.updates || talker in parentUpdatesSucceeded)
            }
        if (!isRuntimeGenerationActive(generation) || ConversationGroupStore.accountKey() != account) return
        val projectedOfficialIds = officialIds.intersect(assigned.keys)
        val nativeHomeMembers = if (projectedOfficialIds.isNotEmpty()) {
            loadNativeHomeMembers(database)
        } else {
            emptyMap()
        }
        val hiddenHomeIds = if (nativeHomeMembers != null) {
            ConversationGroupHomeVisibility.hidden(projectedOfficialIds, nativeHomeMembers)
        } else {
            // A failed native query must not hide an aggregate row as if it were empty.
            projectedOfficialIds
        }
        val nextSnapshot = EffectiveConversationSnapshot(
            account, groups, effectiveConversationIds, projectedOfficialIds, hiddenHomeIds
        )
        val previousSnapshot = publishConversationSnapshot(generation, nextSnapshot) ?: return
        val oldSnapshot = previousSnapshot.value
        val officialProjectionChanged = oldSnapshot == null || oldSnapshot.account != account ||
            oldSnapshot.projectedOfficialIds != nextSnapshot.projectedOfficialIds ||
            (nextSnapshot.projectedOfficialIds.isNotEmpty() &&
                oldSnapshot.conversationIds != nextSnapshot.conversationIds)
        val homeProjectionChanged = oldSnapshot?.hiddenHomeIds != nextSnapshot.hiddenHomeIds
        notifyVirtualGroupRows(
            database,
            activeGroups.filter {
                it.first.id in readyGroupIds &&
                    (officialProjectionChanged || it.first.id in virtualRows.changedGroupIds)
            }
        )
        if (homeProjectionChanged) HLog.i("$TAG 首页投影集有变化，随本次刷新一起重绘")
        // 无论投影集有没有变都要刷一次首页：本模块写 parentRef 走的是微信原生归拢方法
        // 或 SQL 直写 NULL，这两条都不会稳定触发宿主自己的首页通知，不刷就表现为
        // 「开关切了、列表要摸一下屏幕才变」（真机 2026-11-27 实测）。
        ConversationGroupHomeProjection.refresh()
        // Never remove a parent row while a real conversation still needs recovery.
        if (plan.unresolved.isEmpty() && parentUpdatesSucceeded.containsAll(plan.updates.keys)) {
            cleanupVirtualRows(
                database,
                activeGroups.filter { it.first.id in readyGroupIds }
                    .map { virtualTalker(it.first.id) }
                    .toSet()
            )
        }
        val refreshParents = listOfNotNull(oldSnapshot?.takeIf { it.account == account }, nextSnapshot)
            .flatMap { snapshot ->
                snapshot.groups.filter { group ->
                    snapshot.conversationIds[group.id].orEmpty().any { it in snapshot.projectedOfficialIds }
                }.map { virtualTalker(it.id) }
            }.toSet()
        refreshProjectedOfficialGroups(context, account, refreshParents)
        automaticResolution?.takeIf { it.automaticNewGroupsEnabled }
            ?.let { resolution ->
                val observed = resolution.observedConversationGroupIds ?: return@let
                when {
                    !resolution.baselineInitialized -> {
                        ConversationGroupStore.saveAutomaticSeenGroupIds(context, observed)
                    }
                    successfullyProcessedNewGroups.isNotEmpty() -> {
                        val seen = ConversationGroupStore.loadAutomaticSeenGroupIds(context)
                        ConversationGroupStore.saveAutomaticSeenGroupIds(
                            context,
                            seen + successfullyProcessedNewGroups
                        )
                    }
                }
            }
    }

    private fun isRuntimeGenerationActive(generation: Long): Boolean =
        runtimeActive && lifecycleGeneration.get() == generation

    private data class PreviousSnapshot(val value: EffectiveConversationSnapshot?)

    private fun publishConversationSnapshot(
        generation: Long,
        snapshot: EffectiveConversationSnapshot
    ): PreviousSnapshot? = synchronized(lifecycleLock) {
        if (!isRuntimeGenerationActive(generation)) return@synchronized null
        PreviousSnapshot(effectiveConversationSnapshot).also { effectiveConversationSnapshot = snapshot }
    }

    private fun updateAutomaticAvatar(generation: Long, talker: String, source: String?): Boolean =
        synchronized(lifecycleLock) {
            if (!isRuntimeGenerationActive(generation)) return@synchronized false
            if (source == null) automaticAvatarSources.remove(talker) else automaticAvatarSources[talker] = source
            true
        }

    private fun ensureVirtualRows(
        database: com.aeonlab.toolkit.hooks.api.runtime.WeChatDatabaseApi,
        groups: List<Pair<ConversationGroup, GroupSnapshot>>,
        generation: Long
    ): VirtualRowsResult {
        val ready = linkedSetOf<String>()
        val changed = linkedSetOf<String>()
        val currentTalkers = groups.mapTo(hashSetOf()) { virtualTalker(it.first.id) }
        synchronized(lifecycleLock) {
            if (!isRuntimeGenerationActive(generation)) return VirtualRowsResult(ready, changed)
            (automaticAvatarSources.keys - currentTalkers).forEach(automaticAvatarSources::remove)
        }
        groups.forEach { (group, state) ->
            if (!isRuntimeGenerationActive(generation)) return VirtualRowsResult(ready, changed)
            val talker = virtualTalker(group.id)
            var groupChanged = false
            val contactValues = ContentValues().apply {
                put("username", talker)
                put("nickname", group.name)
                put("encryptUsername", "")
                put("type", 0)
                put("verifyFlag", 0)
            }
            val contactResult = upsertRow(database, "rcontact", talker, contactValues)
            if (!contactResult.success) {
                updateAutomaticAvatar(generation, talker, null)
                return@forEach
            }
            groupChanged = contactResult.changed

            val latest = state.latest
            val automaticAvatarSource = latest
                ?.takeIf { group.previewLatestMessage }
                ?.username
                ?.takeIf(String::isNotBlank)
            val previousAvatarSource = automaticAvatarSources[talker]
            if (!updateAutomaticAvatar(generation, talker, automaticAvatarSource)) {
                return VirtualRowsResult(ready, changed)
            }
            if (previousAvatarSource != automaticAvatarSource) groupChanged = true
            val latestAvatar = latest?.takeIf { group.previewLatestMessage }?.let { record ->
                runCatching { WeChatApis.contact().contacts()?.getContact(record.username) }
                    .getOrNull()
            }
            if (latestAvatar != null &&
                (latestAvatar.avatarUrl.isNotBlank() || latestAvatar.avatarBackupUrl.isNotBlank())
            ) {
                val avatarResult = upsertRow(
                    database,
                    "img_flag",
                    talker,
                    ContentValues().apply {
                        put("username", talker)
                        put("reserved1", latestAvatar.avatarUrl)
                        put("reserved2", latestAvatar.avatarBackupUrl)
                    }
                )
                if (avatarResult.changed) groupChanged = true
            } else {
                val avatarExists = database.queryFirstString(
                    "SELECT username FROM img_flag WHERE username=? LIMIT 1",
                    arrayOf(talker),
                    "username"
                ) == talker
                if (avatarExists && database.delete("img_flag", "username=?", arrayOf(talker)) > 0) {
                    groupChanged = true
                }
            }
            val displayedUnread = when (group.unreadCountMode) {
                ConversationGroupUnreadMode.ALL -> state.unreadCount
                ConversationGroupUnreadMode.EXCLUDE_MUTED ->
                    (state.unreadCount - state.mutedUnreadCount).coerceAtLeast(0)
                ConversationGroupUnreadMode.HIDDEN -> 0
            }
            val fallbackPreview = groupSummary(state.totalConversations, displayedUnread)
            val hasNativePreview = group.previewLatestMessage && latest?.let {
                it.content.isNotBlank() || it.digest.isNotBlank()
            } == true
            val aggregateDigest = latest?.takeIf { hasNativePreview }
                ?.let(::aggregateConversationDigest)
            val conversationValues = ContentValues().apply {
                put("username", talker)
                put("parentRef", group.parentId?.let(::virtualTalker).orEmpty())
                put("unReadCount", displayedUnread)
                put("unReadMuteCount", 0)
                put("status", latest?.status ?: 0)
                put("isSend", latest?.isSend ?: 0)
                put("conversationTime", latest?.conversationTime ?: 0L)
                put(
                    "content",
                    if (group.previewLatestMessage) {
                        latest?.content.orEmpty().ifBlank {
                            if (hasNativePreview) "" else fallbackPreview
                        }
                    } else {
                        fallbackPreview
                    }
                )
                put("msgType", if (group.previewLatestMessage) latest?.messageType ?: 0 else 1)
                put(
                    "flag",
                    if (group.pinned) Long.MAX_VALUE - group.order.coerceAtLeast(0)
                    else latest?.conversationTime ?: 0L
                )
                put(
                    "digest",
                    if (group.previewLatestMessage) {
                        aggregateDigest ?: fallbackPreview
                    } else {
                        fallbackPreview
                    }
                )
                put(
                    "digestUser",
                    if (group.previewLatestMessage && aggregateDigest != null) {
                        latest?.username.orEmpty()
                    } else {
                        ""
                    }
                )
                put("hasTrunc", 0)
            }
            val conversationResult = upsertRow(database, "rconversation", talker, conversationValues)
            if (conversationResult.success) {
                ready.add(group.id)
                if (conversationResult.changed) groupChanged = true
            }
            if (groupChanged) changed.add(group.id)
        }
        return VirtualRowsResult(
            readyGroupIds = ready,
            changedGroupIds = changed
        )
    }

    private fun aggregateConversationDigest(record: ConversationRecord): String {
        val raw = record.digest.ifBlank {
            when (record.messageType) {
                1, 10000 -> record.content
                3 -> "[图片]"
                34 -> "[语音]"
                43, 62 -> "[视频]"
                47 -> "[动画表情]"
                48 -> "[位置]"
                else -> "[消息]"
            }
        }
        val resolved = if (record.digestUser.isBlank() || !raw.contains('%')) {
            raw
        } else {
            val sender = runCatching {
                WeChatApis.contact().contacts()?.getContact(record.digestUser)?.displayName()
            }.getOrNull().orEmpty().ifBlank { record.digestUser }
            runCatching { String.format(raw, sender) }.getOrElse {
                raw.replace("%1\$s", sender).replace("%s", sender)
            }
        }
        val body = resolved.trim().ifBlank { "[消息]" }.replace("%", "%%")
        return "%s: $body"
    }

    /**
     * The aggregate row is maintained by Hchat's database sync, so WeChat does not
     * automatically publish a conversation change for it. Reuse the native parent
     * update entry with the existing parent value to notify the homepage and its
     * unread badge without changing the grouping relation.
     */
    private fun notifyVirtualGroupRows(
        database: com.aeonlab.toolkit.hooks.api.runtime.WeChatDatabaseApi,
        groups: List<Pair<ConversationGroup, GroupSnapshot>>
    ) {
        if (groups.isEmpty()) return
        val method = parentUpdateMethod ?: return
        val receiver = conversationStorage?.takeIf(method.declaringClass::isInstance)
            ?: database.storageObjectForMethod(method)
            ?: return
        groups.groupBy { (group, _) -> group.parentId?.let(::virtualTalker).orEmpty() }
            .forEach { (parentRef, states) ->
                states.map { (group, _) -> virtualTalker(group.id) }
                    .chunked(200)
                    .forEach { talkers ->
                        runCatching {
                            val usernames = talkers.toTypedArray()
                            if (method.parameterTypes.size == 2) {
                                KavaReflector.invokeOrThrow(method, receiver, usernames, parentRef)
                            } else {
                                KavaReflector.invokeOrThrow(
                                    method,
                                    receiver,
                                    usernames,
                                    parentRef,
                                    true,
                                    parentRef.isNotBlank()
                                )
                            }
                        }.onFailure {
                            HLog.e(
                                "$TAG 通知虚拟分组会话刷新失败: count=${talkers.size} " +
                                    "parent=$parentRef ${it.message}",
                                it
                            )
                        }
                    }
            }
    }

    private fun upsertRow(
        database: com.aeonlab.toolkit.hooks.api.runtime.WeChatDatabaseApi,
        table: String,
        talker: String,
        values: ContentValues
    ): UpsertResult {
        val columns = values.keySet().toList()
        val existing = queryRow(database, table, talker, columns)
        if (existing != null && rowMatches(existing, values)) {
            return UpsertResult(success = true, changed = false)
        }
        val success = if (existing != null) {
            database.update(table, values, "username=?", arrayOf(talker)) > 0 ||
                queryRow(database, table, talker, columns)?.let { rowMatches(it, values) } == true
        } else {
            database.insert(table, "username", values) >= 0L ||
                queryRow(database, table, talker, columns)?.let { rowMatches(it, values) } == true
        }
        if (!success) HLog.e("$TAG 写入虚拟分组入口失败: table=$table talker=$talker")
        return UpsertResult(success = success, changed = success)
    }

    private fun queryRow(
        database: com.aeonlab.toolkit.hooks.api.runtime.WeChatDatabaseApi,
        table: String,
        talker: String,
        columns: List<String>
    ): Map<String, Any>? {
        if (columns.isEmpty()) return null
        return database.query(
            "SELECT ${columns.joinToString(",")} FROM $table WHERE username=? LIMIT 1",
            arrayOf(talker)
        ).firstOrNull()
    }

    private fun rowMatches(row: Map<String, Any>, values: ContentValues): Boolean {
        return values.keySet().all { key -> databaseValueEquals(row[key], values.get(key)) }
    }

    private fun databaseValueEquals(actual: Any?, expected: Any?): Boolean {
        if (actual is ByteArray && expected is ByteArray) return actual.contentEquals(expected)
        if (actual is Number && expected is Number) {
            val floatingPoint = actual is Float || actual is Double ||
                expected is Float || expected is Double
            return if (floatingPoint) actual.toDouble() == expected.toDouble()
            else actual.toLong() == expected.toLong()
        }
        return actual == expected
    }

    /**
     * 关闭分组时回查「还有哪些真实会话挂在模块父级下」。
     *
     * 删除虚拟父行必须以后置引用检查为前提：父行没了而真实会话的 parentRef 仍指向它时，
     * 微信首页既不会把这些会话归到分组，也不会归到根级，它们会直接消失。
     */
    private fun loadVirtualRowReferences(
        database: com.aeonlab.toolkit.hooks.api.runtime.WeChatDatabaseApi
    ): VirtualRowReferences {
        val cursor = database.rawQuery(
            "SELECT username,parentRef FROM rconversation WHERE parentRef LIKE ? OR parentRef LIKE ?",
            arrayOf("$VIRTUAL_PREFIX%", "$PARENT_PREFIX%")
        ) ?: throw IllegalStateException("读取残留分组引用失败")
        val realTalkers = linkedSetOf<String>()
        val virtualTalkers = linkedSetOf<String>()
        try {
            val username = cursor.getColumnIndexOrThrow("username")
            while (cursor.moveToNext()) {
                val talker = cursor.getString(username).orEmpty()
                if (talker.isBlank()) continue
                if (isVirtualTalker(talker)) virtualTalkers.add(talker) else realTalkers.add(talker)
            }
        } finally {
            cursor.close()
        }
        return VirtualRowReferences(realTalkers, virtualTalkers)
    }

    private data class VirtualRowReferences(
        val realTalkers: Set<String>,
        val virtualTalkers: Set<String>
    )

    private fun cleanupVirtualRows(
        database: com.aeonlab.toolkit.hooks.api.runtime.WeChatDatabaseApi,
        desiredTalkers: Set<String>
    ) {
        val existing = linkedSetOf<String>()
        listOf("rconversation", "rcontact", "img_flag").forEach { table ->
            database.query(
                "SELECT username FROM $table WHERE username LIKE ?",
                arrayOf("$VIRTUAL_PREFIX%")
            ).forEach { row ->
                value(row, "username").takeIf(String::isNotBlank)?.let(existing::add)
            }
        }
        (existing - desiredTalkers).forEach { talker ->
            automaticAvatarSources.remove(talker)
            val deleted = runCatching {
                WeChatApis.conversations()?.deleteConversation(talker) == true
            }.getOrDefault(false)
            if (!deleted) {
                database.delete("rconversation", "username=?", arrayOf(talker))
            }
            database.delete("rcontact", "username=?", arrayOf(talker))
            database.delete("img_flag", "username=?", arrayOf(talker))
        }
    }

    private fun updateParentRefs(
        database: com.aeonlab.toolkit.hooks.api.runtime.WeChatDatabaseApi,
        talkers: List<String>,
        parentRef: String
    ): Boolean {
        if (talkers.isEmpty()) return true
        val method = parentUpdateMethod ?: return false
        val receiver = conversationStorage?.takeIf(method.declaringClass::isInstance)
            ?: database.storageObjectForMethod(method)
        if (receiver == null) return false
        return runCatching {
            val usernames = talkers.toTypedArray()
            if (method.parameterTypes.size == 2) {
                KavaReflector.invokeOrThrow(method, receiver, usernames, parentRef)
            } else {
                KavaReflector.invokeOrThrow(method, receiver, usernames, parentRef, true, true)
            }
            val placeholders = List(talkers.size) { "?" }.joinToString(",")
            // 根级必须落成 SQL NULL：微信首页按 parentRef is null 查询，
            // 只写空串照样查不到，会话会继续藏在列表外（支线版踩过这个坑）。
            val matched = if (parentRef.isEmpty()) {
                database.update(
                    "rconversation",
                    ContentValues().apply { putNull("parentRef") },
                    "username IN ($placeholders)",
                    talkers.toTypedArray()
                )
                database.queryFirstString(
                    "SELECT COUNT(*) AS matched FROM rconversation " +
                        "WHERE username IN ($placeholders) AND parentRef IS NULL",
                    talkers.toTypedArray(),
                    "matched"
                ).toIntOrNull() ?: 0
            } else {
                database.queryFirstString(
                    "SELECT COUNT(*) AS matched FROM rconversation " +
                        "WHERE username IN ($placeholders) AND IFNULL(parentRef,'')=?",
                    (talkers + parentRef).toTypedArray(),
                    "matched"
                ).toIntOrNull() ?: 0
            }
            if (matched != talkers.size) {
                throw IllegalStateException("数据库仅更新 $matched/${talkers.size} 条会话")
            }
            true
        }.onFailure {
            HLog.e("$TAG 调用微信原生会话归拢失败: count=${talkers.size} ${it.message}", it)
        }.getOrDefault(false)
    }

    private fun captureConversationStorage(candidate: Any?, method: Method, context: Context, generation: Long) {
        if (candidate == null || !method.declaringClass.isInstance(candidate)) return
        synchronized(lifecycleLock) {
            if (!isRuntimeGenerationActive(generation) || conversationStorage === candidate) return
            conversationStorage = candidate
        }
        syncAsync(context)
    }

    private fun loadOriginalParentRefs(
        prefs: SharedPreferences,
        account: String
    ): Map<String, String> {
        val root = JSONObject(prefs.getString(KEY_ORIGINAL_PARENT_REFS, "{}").orEmpty().ifBlank { "{}" })
        if (!root.has(account)) return emptyMap()
        val accountObject = root.getJSONObject(account)
        return buildMap {
            val keys = accountObject.keys()
            while (keys.hasNext()) {
                val talker = keys.next()
                val parent = accountObject.get(talker)
                require(parent is String) { "原始会话父级格式异常: account=$account talker=$talker" }
                if (talker.isNotBlank()) put(talker, parent)
            }
        }
    }

    private fun saveOriginalParentRefs(
        prefs: SharedPreferences,
        account: String,
        values: Map<String, String>,
        forceWrite: Boolean = false
    ) {
        val root = JSONObject(prefs.getString(KEY_ORIGINAL_PARENT_REFS, "{}").orEmpty().ifBlank { "{}" })
        if (values.isEmpty()) {
            root.remove(account)
        } else {
            val accountObject = JSONObject()
            values.forEach { (talker, parentRef) -> accountObject.put(talker, parentRef) }
            root.put(account, accountObject)
        }
        val updated = root.toString()
        if (!forceWrite && updated == prefs.getString(KEY_ORIGINAL_PARENT_REFS, "{}")) return
        check(prefs.edit().putString(KEY_ORIGINAL_PARENT_REFS, updated).commit()) {
            "保存原始 parentRef 失败: account=$account"
        }
    }

    private fun locateQueryMethod(context: FeatureContext): Method? {
        return loadCached(context, CACHE_QUERY, ::isQueryMethod) ?: locateAndCache(
            context,
            CACHE_QUERY,
            FindMethod().apply {
                matcher(MethodMatcher().apply {
                    declaredClass("com.tencent.mm.storage.", StringMatchType.Contains, false)
                    usingStrings(listOf(QUERY_ANCHOR, "parentRef is null", "message_fold"))
                })
            },
            ::isQueryMethod
        )
    }

    private fun locateShareRecentAdapterResetMethod(context: FeatureContext): Method? {
        return loadCached(context, CACHE_SHARE_RECENT_ADAPTER_RESET, ::isShareRecentAdapterResetMethod)
            ?: locateAndCache(
                context,
                CACHE_SHARE_RECENT_ADAPTER_RESET,
                FindMethod().apply {
                    matcher(MethodMatcher().apply {
                        declaredClass(
                            "com.tencent.mm.ui.contact.",
                            StringMatchType.StartsWith,
                            false
                        )
                        usingStrings(
                            listOf(
                                SHARE_RECENT_ADAPTER_TAG,
                                "resetData",
                                SHARE_RECENT_RESET_ANCHOR
                            )
                        )
                    })
                },
                ::isShareRecentAdapterResetMethod
            )
    }

    private fun locateShareRecentForwardQueryMethod(context: FeatureContext): Method? {
        return loadCached(
            context,
            CACHE_SHARE_RECENT_FORWARD_QUERY,
            ::isShareRecentForwardQueryMethod
        ) ?: locateAndCache(
            context,
            CACHE_SHARE_RECENT_FORWARD_QUERY,
            FindMethod().apply {
                matcher(MethodMatcher().apply {
                    declaredClass("com.tencent.mm.storage.", StringMatchType.StartsWith, false)
                    usingStrings(
                        listOf(
                            QUERY_ANCHOR,
                            SHARE_RECENT_FORWARD_ORDER_ANCHOR,
                            "conversationboxservice"
                        )
                    )
                })
            },
            ::isShareRecentForwardQueryMethod
        )
    }

    private fun locateParentUpdateMethod(context: FeatureContext): Method? {
        return loadCached(context, CACHE_PARENT_UPDATE, ::isParentUpdateMethod) ?: locateAndCache(
            context,
            CACHE_PARENT_UPDATE,
            FindMethod().apply {
                matcher(MethodMatcher().apply {
                    declaredClass("com.tencent.mm.storage.", StringMatchType.Contains, false)
                    usingStrings(
                        listOf(
                            "Update rconversation set parentRef = '",
                            "' where 1 != 1 "
                        )
                    )
                })
            },
            ::isParentUpdateMethod
        )
    }

    private fun locateNativeSetPinnedMethod(context: FeatureContext): Method? {
        return loadCached(context, CACHE_NATIVE_SET_PINNED, ::isNativePinnedUpdateMethod)
            ?: locateAndCache(
                context,
                CACHE_NATIVE_SET_PINNED,
                FindMethod().apply {
                    matcher(MethodMatcher().apply {
                        declaredClass("com.tencent.mm.storage.", StringMatchType.Contains, false)
                        usingEqStrings("[setPlacedTop] flag=%s result=%s")
                    })
                },
                ::isNativePinnedUpdateMethod
            )
    }

    private fun locateNativeUnsetPinnedMethod(context: FeatureContext): Method? {
        return loadCached(context, CACHE_NATIVE_UNSET_PINNED, ::isNativePinnedUpdateMethod)
            ?: locateAndCache(
                context,
                CACHE_NATIVE_UNSET_PINNED,
                FindMethod().apply {
                    matcher(MethodMatcher().apply {
                        declaredClass("com.tencent.mm.storage.", StringMatchType.Contains, false)
                        usingEqStrings("unSetPlacedTop conversation failed")
                    })
                },
                ::isNativePinnedUpdateMethod
            )
    }

    private fun locateClickMethod(context: FeatureContext): Method? {
        return loadCached(context, CACHE_CLICK, ::isClickMethod) ?: locateAndCache(
            context,
            CACHE_CLICK,
            FindMethod().apply {
                matcher(MethodMatcher().apply {
                    declaredClass("com.tencent.mm.ui.conversation.", StringMatchType.Contains, false)
                    usingStrings(listOf(CLICK_TAG, CLICK_ANCHOR))
                })
            },
            ::isClickMethod
        )
    }

    private fun locateNativeGroupQueryMethod(context: FeatureContext): Method? {
        return loadCached(context, CACHE_NATIVE_GROUP_QUERY, ::isNativeGroupQueryMethod)
            ?: locateAndCache(
                context,
                CACHE_NATIVE_GROUP_QUERY,
                FindMethod().apply {
                    matcher(MethodMatcher().apply {
                        declaredClass("com.tencent.mm.storage.", StringMatchType.Contains, false)
                        usingStrings(listOf(NATIVE_GROUP_QUERY_ANCHOR, NATIVE_GROUP_PARENT_ANCHOR))
                    })
                },
                ::isNativeGroupQueryMethod
            )
    }

    private fun locateNativeGroupClickMethod(context: FeatureContext): Method? {
        return loadCached(context, CACHE_NATIVE_GROUP_CLICK, ::isClickMethod) ?: locateAndCache(
            context,
            CACHE_NATIVE_GROUP_CLICK,
            FindMethod().apply {
                matcher(MethodMatcher().apply {
                    declaredClass("com.tencent.mm.ui.conversation.", StringMatchType.Contains, false)
                    usingStrings(
                        listOf(
                            NATIVE_GROUP_TAG,
                            "user should not be null. position:%d, size:%d",
                            "specific_chat_from_scene",
                            "chat_from_scene_for_group_chats"
                        )
                    )
                })
            },
            ::isClickMethod
        )
    }

    private fun locateNativeGroupMenuMethods(context: FeatureContext): NativeGroupMenuMethods? {
        val prefs = DexMethodCache.prefs(context.hostContext(), CACHE_PREFS)
        val runtimeKey = DexMethodCache.runtimeKey(context.hostContext(), context.hostClassLoader())
        val cachedCreate = DexMethodCache.load(
            prefs,
            runtimeKey,
            context.hostClassLoader(),
            CACHE_NATIVE_GROUP_MENU_CREATE
        )
        val cachedClick = DexMethodCache.load(
            prefs,
            runtimeKey,
            context.hostClassLoader(),
            CACHE_NATIVE_GROUP_MENU_CLICK
        )
        if (cachedCreate != null && cachedClick != null &&
            nativeGroupMenuPairOwner(cachedCreate, cachedClick) != null
        ) {
            return NativeGroupMenuMethods(cachedCreate, cachedClick)
        }
        val methods = runCatching {
            val createCandidates = context.dexKitBridge().findMethod(
                FindMethod().apply {
                    matcher(MethodMatcher().apply {
                        declaredClass(
                            "com.tencent.mm.ui.conversation.",
                            StringMatchType.StartsWith,
                            false
                        )
                        name("onCreateContextMenu")
                        returnType("void")
                        paramTypes(
                            "android.view.ContextMenu",
                            "android.view.View",
                            "android.view.ContextMenu\$ContextMenuInfo"
                        )
                    })
                }
            ).mapNotNull {
                runCatching { it.getMethodInstance(context.hostClassLoader()) }.getOrNull()
            }.filter(::isNativeGroupMenuCreateMethod)
            val clickCandidates = context.dexKitBridge().findMethod(
                FindMethod().apply {
                    matcher(MethodMatcher().apply {
                        declaredClass(
                            "com.tencent.mm.ui.conversation.",
                            StringMatchType.StartsWith,
                            false
                        )
                        name("onMMMenuItemSelected")
                        returnType("void")
                        paramTypes("android.view.MenuItem", "int")
                    })
                }
            ).mapNotNull {
                runCatching { it.getMethodInstance(context.hostClassLoader()) }.getOrNull()
            }.filter(::isNativeGroupMenuClickMethod)
            createCandidates.flatMap { create ->
                clickCandidates.mapNotNull { click ->
                    nativeGroupMenuPairOwner(create, click)
                        ?.let { NativeGroupMenuMethods(create, click) }
                }
            }.distinctBy { it.create.toGenericString() + it.click.toGenericString() }
                .singleOrNull()
        }.onFailure {
            HLog.e("$TAG 定位微信原生分组长按菜单失败: ${it.message}", it)
        }.getOrNull()
        if (methods == null) {
            DexMethodCache.clear(prefs, runtimeKey, CACHE_NATIVE_GROUP_MENU_CREATE)
            DexMethodCache.clear(prefs, runtimeKey, CACHE_NATIVE_GROUP_MENU_CLICK)
            HLog.e("$TAG 微信原生分组长按菜单缺失或候选不唯一")
        } else {
            DexMethodCache.save(prefs, runtimeKey, CACHE_NATIVE_GROUP_MENU_CREATE, methods.create)
            DexMethodCache.save(prefs, runtimeKey, CACHE_NATIVE_GROUP_MENU_CLICK, methods.click)
        }
        return methods
    }

    private fun locateNativeGroupRefreshMethod(context: FeatureContext): Method? {
        return loadCached(context, CACHE_NATIVE_GROUP_REFRESH, ::isNativeGroupRefreshMethod)
            ?: locateAndCache(
                context,
                CACHE_NATIVE_GROUP_REFRESH,
                FindMethod().apply {
                    matcher(MethodMatcher().apply {
                        declaredClass("com.tencent.mm.ui.conversation.", StringMatchType.Contains, false)
                        usingEqStrings(NATIVE_GROUP_REFRESH_ANCHOR)
                    })
                },
                ::isNativeGroupRefreshMethod
            )
    }

    private fun locateNativeGroupMarkReadMethod(context: FeatureContext): Method? {
        return loadCached(context, CACHE_NATIVE_GROUP_MARK_READ, ::isNativeGroupMarkReadMethod)
            ?: locateAndCache(
                context,
                CACHE_NATIVE_GROUP_MARK_READ,
                FindMethod().apply {
                    matcher(MethodMatcher().apply {
                        declaredClass("com.tencent.mm.storage.", StringMatchType.Contains, false)
                        usingStrings(
                            listOf("update conversation failed", NATIVE_GROUP_MARK_READ_ANCHOR)
                        )
                    })
                },
                ::isNativeGroupMarkReadMethod
            )
    }

    private fun locateNativeGroupStatusNotifyMethod(context: FeatureContext): Method? {
        return loadCached(context, CACHE_NATIVE_GROUP_STATUS_NOTIFY, ::isNativeGroupStatusNotifyMethod)
            ?: locateAndCache(
                context,
                CACHE_NATIVE_GROUP_STATUS_NOTIFY,
                FindMethod().apply {
                    matcher(MethodMatcher().apply {
                        usingEqStrings(NATIVE_GROUP_STATUS_ANCHOR)
                    })
                },
                ::isNativeGroupStatusNotifyMethod
            )
    }

    private fun locateNativeHideConversationMethod(context: FeatureContext): Method? {
        return loadCached(context, CACHE_NATIVE_HIDE_CONVERSATION, ::isNativeHideConversationMethod)
            ?: locateAndCache(
                context,
                CACHE_NATIVE_HIDE_CONVERSATION,
                FindMethod().apply {
                    matcher(MethodMatcher().apply {
                        usingEqStrings(NATIVE_HIDDEN_PARENT)
                    })
                },
                ::isNativeHideConversationMethod
            )
    }

    private fun loadCached(context: FeatureContext, key: String, predicate: (Method) -> Boolean): Method? {
        val prefs = DexMethodCache.prefs(context.hostContext(), CACHE_PREFS)
        val runtimeKey = DexMethodCache.runtimeKey(context.hostContext(), context.hostClassLoader())
        return DexMethodCache.load(prefs, runtimeKey, context.hostClassLoader(), key)?.takeIf(predicate)
    }

    private fun locateAndCache(
        context: FeatureContext,
        key: String,
        query: FindMethod,
        predicate: (Method) -> Boolean
    ): Method? {
        val prefs = DexMethodCache.prefs(context.hostContext(), CACHE_PREFS)
        val runtimeKey = DexMethodCache.runtimeKey(context.hostContext(), context.hostClassLoader())
        val method = runCatching {
            context.dexKitBridge().findMethod(query).asSequence()
                .mapNotNull { runCatching { it.getMethodInstance(context.hostClassLoader()) }.getOrNull() }
                .firstOrNull(predicate)
        }.onFailure {
            HLog.e("$TAG 定位微信会话入口失败 key=$key: ${it.message}", it)
        }.getOrNull()
        if (method != null) {
            DexMethodCache.save(prefs, runtimeKey, key, method)
        } else {
            DexMethodCache.clear(prefs, runtimeKey, key)
        }
        return method
    }

    private fun isQueryMethod(method: Method): Boolean {
        val types = method.parameterTypes
        return !Modifier.isAbstract(method.modifiers) &&
            Cursor::class.java.isAssignableFrom(method.returnType) &&
            types.size == 5 &&
            types[0] == Integer.TYPE &&
            List::class.java.isAssignableFrom(types[1]) &&
            types[2] == String::class.java &&
            types[3] == java.lang.Boolean.TYPE &&
            types[4] == String::class.java
    }

    private fun isShareRecentAdapterResetMethod(method: Method): Boolean {
        return !Modifier.isStatic(method.modifiers) && !Modifier.isAbstract(method.modifiers) &&
            method.returnType == Void.TYPE && method.parameterTypes.isEmpty()
    }

    private fun isShareRecentForwardQueryMethod(method: Method): Boolean {
        val types = method.parameterTypes
        return !Modifier.isStatic(method.modifiers) && !Modifier.isAbstract(method.modifiers) &&
            Cursor::class.java.isAssignableFrom(method.returnType) && types.size == 6 &&
            List::class.java.isAssignableFrom(types[0]) && types[1] == Integer.TYPE &&
            List::class.java.isAssignableFrom(types[2]) && types[3] == String::class.java &&
            types[4] == java.lang.Boolean.TYPE && types[5] == String::class.java
    }

    private fun isParentUpdateMethod(method: Method): Boolean {
        val types = method.parameterTypes
        return !Modifier.isStatic(method.modifiers) && !Modifier.isAbstract(method.modifiers) &&
            method.returnType == Void.TYPE && types.size in setOf(2, 4) && types[0].isArray &&
            types[0].componentType == String::class.java && types[1] == String::class.java &&
            (types.size == 2 ||
                types[2] == java.lang.Boolean.TYPE && types[3] == java.lang.Boolean.TYPE)
    }

    private fun isNativePinnedUpdateMethod(method: Method): Boolean {
        val types = method.parameterTypes
        return !Modifier.isStatic(method.modifiers) && !Modifier.isAbstract(method.modifiers) &&
            method.returnType == java.lang.Boolean.TYPE && types.size == 1 &&
            types[0] == String::class.java
    }

    private fun isNativeHideConversationMethod(method: Method): Boolean {
        val types = method.parameterTypes
        return Modifier.isStatic(method.modifiers) && !Modifier.isAbstract(method.modifiers) &&
            method.returnType == Void.TYPE && types.size == 1 &&
            types[0] == String::class.java
    }

    private fun isNativeGroupQueryMethod(method: Method): Boolean {
        val types = method.parameterTypes
        return !Modifier.isStatic(method.modifiers) && !Modifier.isAbstract(method.modifiers) &&
            Cursor::class.java.isAssignableFrom(method.returnType) && types.size == 4 &&
            types[0] == Integer.TYPE && List::class.java.isAssignableFrom(types[1]) &&
            types[2] == String::class.java && types[3] == Integer.TYPE
    }

    private fun isNativeGroupMarkReadMethod(method: Method): Boolean {
        val types = method.parameterTypes
        return !Modifier.isStatic(method.modifiers) && !Modifier.isAbstract(method.modifiers) &&
            method.returnType == java.lang.Boolean.TYPE && types.size == 1 &&
            types[0] == String::class.java
    }

    private fun isNativeGroupMenuCreateMethod(method: Method): Boolean {
        val types = method.parameterTypes
        return !Modifier.isStatic(method.modifiers) && !Modifier.isAbstract(method.modifiers) &&
            method.returnType == Void.TYPE && types.size == 3 &&
            ContextMenu::class.java.isAssignableFrom(types[0]) &&
            View::class.java.isAssignableFrom(types[1]) &&
            types[2].name == "android.view.ContextMenu\$ContextMenuInfo" &&
            nativeGroupMenuOwner(method) != null
    }

    private fun isNativeGroupMenuClickMethod(method: Method): Boolean {
        val types = method.parameterTypes
        return !Modifier.isStatic(method.modifiers) && !Modifier.isAbstract(method.modifiers) &&
            method.returnType == Void.TYPE && types.size == 2 &&
            MenuItem::class.java.isAssignableFrom(types[0]) && types[1] == Integer.TYPE
    }

    private fun nativeGroupMenuPairOwner(create: Method, click: Method): Class<*>? {
        if (!isNativeGroupMenuCreateMethod(create) || !isNativeGroupMenuClickMethod(click)) {
            return null
        }
        val owner = nativeGroupMenuOwner(create) ?: return null
        return owner.takeIf {
            KavaReflector.declaredConstructors(click.declaringClass).any { constructor ->
                owner in constructor.parameterTypes
            }
        }
    }

    private fun nativeGroupMenuOwner(create: Method): Class<*>? {
        return KavaReflector.declaredConstructors(create.declaringClass)
            .asSequence()
            .flatMap { it.parameterTypes.asSequence() }
            .distinct()
            .firstOrNull { candidate ->
                KavaReflector.declaredFields(candidate).any {
                    it.type.name == NATIVE_GROUP_FRAGMENT
                } && KavaReflector.findMethod(
                    candidate,
                    "onItemLongClick",
                    AdapterView::class.java,
                    View::class.java,
                    Integer.TYPE,
                    java.lang.Long.TYPE
                )?.let { method ->
                    method.returnType == java.lang.Boolean.TYPE &&
                        !Modifier.isAbstract(method.modifiers)
                } == true
            }
    }

    private fun isNativeGroupRefreshMethod(method: Method): Boolean {
        val types = method.parameterTypes
        if (Modifier.isStatic(method.modifiers) || Modifier.isAbstract(method.modifiers) ||
            method.returnType != Void.TYPE || types.isNotEmpty()
        ) {
            return false
        }
        return KavaReflector.declaredConstructors(method.declaringClass).any { constructor ->
            val constructorTypes = constructor.parameterTypes
            constructorTypes.size == 3 &&
                Context::class.java.isAssignableFrom(constructorTypes[0]) &&
                constructorTypes[1] == String::class.java
        }
    }

    private fun isNativeGroupStatusNotifyMethod(method: Method): Boolean {
        val types = method.parameterTypes
        return Modifier.isStatic(method.modifiers) && !Modifier.isAbstract(method.modifiers) &&
            method.returnType == Void.TYPE && types.size == 2 &&
            types[0] == String::class.java && types[1] == Integer.TYPE
    }

    private fun isClickMethod(method: Method): Boolean {
        return itemClickSignature(method) && method.returnType == Void.TYPE
    }

    private fun itemClickSignature(method: Method): Boolean {
        val types = method.parameterTypes
        return !Modifier.isStatic(method.modifiers) && !Modifier.isAbstract(method.modifiers) &&
            types.size == 4 && AdapterView::class.java.isAssignableFrom(types[0]) &&
            View::class.java.isAssignableFrom(types[1]) && types[2] == Integer.TYPE &&
            types[3] == java.lang.Long.TYPE
    }

    private fun hook(method: Method, callback: XC_MethodHook): Boolean {
        if (!hookedMethods.add(method)) return true
        return runCatching {
            HookRegistry.get().hook(method, callback)
            true
        }.getOrElse {
            hookedMethods.remove(method)
            HLog.e("$TAG Hook 安装失败: ${method.toGenericString()} ${it.message}", it)
            false
        }
    }

    private fun virtualTalkerFromItem(item: Any): String? {
        val direct = conversationTalkerFromItem(item)?.takeIf(::isVirtualTalker)
        if (direct != null) return direct
        var current: Class<*>? = item.javaClass
        while (current != null && current != Any::class.java) {
            KavaReflector.declaredFields(current).forEach { field ->
                if (field.type == String::class.java) {
                    val value = KavaReflector.readField(field, item) as? String
                    if (isVirtualTalker(value)) return value
                }
            }
            current = current.superclass
        }
        return null
    }

    private fun conversationTalkerFromItem(item: Any): String? {
        return sequenceOf("field_username", "username", "userName")
            .mapNotNull { KavaReflector.readField(item, it)?.toString() }
            .firstOrNull { it.isNotBlank() }
    }

    private fun currentLauncherActivity(): Activity? {
        return runCatching {
            val atClass = Class.forName("android.app.ActivityThread")
            val activityThread = atClass.getMethod("currentActivityThread").invoke(null)
            val field = atClass.getDeclaredField("mActivities")
            field.isAccessible = true
            val records = field.get(activityThread) as? Map<*, *> ?: return null
            records.values.forEach { record ->
                if (record == null) return@forEach
                val actField = record.javaClass.getDeclaredField("activity")
                actField.isAccessible = true
                val activity = actField.get(record) as? Activity ?: return@forEach
                if (!activity.isFinishing && !activity.isDestroyed &&
                    activity.javaClass.name.contains("LauncherUI")
                ) {
                    return activity
                }
            }
            null
        }.getOrNull()
    }

    private fun findActivity(context: Context?): Activity? {
        var current = context
        repeat(8) {
            when (current) {
                is Activity -> return current as Activity
                is ContextWrapper -> current = (current as ContextWrapper).baseContext
                else -> return null
            }
        }
        return null
    }

    private fun groupSummary(count: Int, unread: Int): String {
        return if (unread > 0) "$count 个会话 · $unread 条未读" else "$count 个会话"
    }

    private fun stableGroupKey(groupId: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(groupId.toByteArray(Charsets.UTF_8))
        val hex = CharArray(32)
        val digits = "0123456789abcdef"
        repeat(16) { index ->
            val value = bytes[index].toInt() and 0xff
            hex[index * 2] = digits[value ushr 4]
            hex[index * 2 + 1] = digits[value and 0x0f]
        }
        return String(hex)
    }

    private fun value(row: Map<String, Any>, key: String): String = row[key]?.toString().orEmpty()

    private fun intValue(row: Map<String, Any>, key: String): Int =
        (row[key] as? Number)?.toInt() ?: value(row, key).toIntOrNull() ?: 0

    private fun longValue(row: Map<String, Any>, key: String): Long =
        (row[key] as? Number)?.toLong() ?: value(row, key).toLongOrNull() ?: 0L

    private class ConversationMenuTarget(activity: Activity, val talker: String) {
        val activity = WeakReference(activity)
    }

    private data class NativeGroupMenuMethods(
        val create: Method,
        val click: Method
    )

    private class NativeGroupLongClickTarget(
        activity: Activity,
        val talker: String,
        val groupId: String,
        fragment: Any
    ) {
        val activity = WeakReference(activity)
        val fragment = WeakReference(fragment)
    }

    private data class NativeGroupMenuTarget(
        val target: NativeGroupLongClickTarget,
        val action: NativeGroupMenuAction,
        val extensionItemId: Int? = null
    )

    private enum class NativeGroupMenuAction {
        REMOVE,
        MOVE,
        PIN,
        UNPIN,
        BOTTOM,
        UNBOTTOM,
        EXTENSION
    }

    private data class GroupSnapshot(
        val totalConversations: Int,
        val unreadCount: Int,
        val mutedUnreadCount: Int,
        val latest: ConversationRecord?
    )

    private data class UpsertResult(
        val success: Boolean,
        val changed: Boolean
    )

    private data class VirtualRowsResult(
        val readyGroupIds: Set<String>,
        val changedGroupIds: Set<String>
    )

    private data class EffectiveConversationSnapshot(
        val account: String,
        val groups: List<ConversationGroup>,
        val conversationIds: Map<String, List<String>>,
        val projectedOfficialIds: Set<String>,
        val hiddenHomeIds: Set<String>
    )

    private data class ConversationRecord(
        val username: String,
        val unreadCount: Int,
        val wechatMuted: Boolean,
        val status: Int,
        val isSend: Int,
        val conversationTime: Long,
        val content: String,
        val messageType: Int,
        val flag: Long,
        val digest: String,
        val digestUser: String
    )

}
