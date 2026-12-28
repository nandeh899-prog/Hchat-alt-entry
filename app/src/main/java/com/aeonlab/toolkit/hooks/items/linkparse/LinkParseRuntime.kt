package com.aeonlab.toolkit.hooks.items.linkparse

import android.media.MediaMetadataRetriever
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.aeonlab.toolkit.media.AudioTransformBridge
import android.os.SystemClock
import android.util.Log
import com.aeonlab.toolkit.hooks.api.core.WeChatApis
import com.aeonlab.toolkit.hooks.api.message.WeChatMessageChangeApi
import com.aeonlab.toolkit.hooks.core.FeatureContext
import com.aeonlab.toolkit.hooks.core.DexInstallScheduler
import com.aeonlab.toolkit.hooks.core.HookRegistry
import com.aeonlab.toolkit.hooks.api.model.WeChatMessage
import com.aeonlab.toolkit.dexkit.DexMethodCache
import com.aeonlab.toolkit.utils.KavaReflector
import com.aeonlab.toolkit.utils.HLog
import com.aeonlab.toolkit.xposed.compat.XC_MethodHook
import com.aeonlab.toolkit.preferences.AeonLabStorage
import java.io.File
import java.lang.reflect.Method
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedDeque
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

internal class LinkParseRuntime(private val context: FeatureContext) {
    private val host = context.hostContext().applicationContext ?: context.hostContext()
    private val settings = LinkParseSettings(host)
    private val claims = MessageClaims(AeonLabStorage.preferences(host, HISTORY_PREFS))
    private val methodPrefs = DexMethodCache.prefs(host, METHOD_CACHE_PREFS)
    private val client = WorkVideoClient()
    private val audioBridge by lazy { AudioTransformBridge() }
    private val main = Handler(Looper.getMainLooper())
    private val menu = LinkParseMessageMenu(context, settings, ::manual, ::notice)

    fun installMenu(): Boolean = !stopped && menu.install()

    private fun notice(text: String) {
        main.post {
            if (!stopped) Toast.makeText(host, text, Toast.LENGTH_SHORT).show()
        }
    }

    private fun manual(talker: String, id: Long, match: WorkLinkMatcher.Match, action: LinkParseAction) {
        if (stopped || id <= 0L || talker.isBlank() || !settings.permitsManual(match.platform, action)) return
        submit(talker, match, false, false, false, "manual:${action.name}:${key(talker, id)}",
            0L, SystemClock.elapsedRealtime(), action)
    }

    private fun permitted(action: LinkParseAction, match: WorkLinkMatcher.Match, talker: String,
                          group: Boolean, outgoing: Boolean, atMe: Boolean): Boolean {
        if (stopped || talker.isBlank()) return false
        return if (action == LinkParseAction.AUTO) {
            settings.mediaRules().anyAutomatic() && settings.allows(match.platform, talker, group, outgoing, atMe)
        } else settings.permitsManual(match.platform, action)
    }

    private fun failure(action: LinkParseAction, text: String) {
        if (action != LinkParseAction.AUTO) notice(text)
    }

    private val imageClient = WorkImageClient()
    private val pending = HashSet<String>()
    private val pendingUploads = ConcurrentHashMap<String, ConcurrentLinkedDeque<PendingUpload>>()
    private val nextTaskId = AtomicLong(0)
    private val executor = ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, ArrayBlockingQueue(3), { r ->
        Thread(r, "HchatLinkParse").apply { isDaemon = true }
    }, ThreadPoolExecutor.AbortPolicy())
    private val cleaner = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "HchatLinkParseCleanup").apply { isDaemon = true }
    }
    @Volatile private var stopped = false
    @Volatile private var messageWriteHookInstalled = false

    private data class VideoMetadata(
        val durationMs: Long,
        val width: Int,
        val height: Int,
        val rotation: Int,
        val codec: String
    )

    private enum class UploadKind(val label: String) { VIDEO("video"), IMAGE("image") }

    private data class PendingUpload(
        val taskId: Long,
        val kind: UploadKind,
        val enqueuedAt: Long,
        val createdAt: Long,
        val file: File
    )

    fun install(track: (Any) -> Unit) {
        cleaner.scheduleWithFixedDelay({
            runCatching {
                cleanup(File(host.cacheDir, CACHE_DIR))
                cleanupPendingUploads()
            }
        }, 0, 30, TimeUnit.MINUTES)
        DexInstallScheduler.schedule("link_parse_message_write", "链接解析消息写入", DexInstallScheduler.Stage.WARMUP) { installMessageWriteHook() }
        val changes = WeChatApis.message().changes()
        if (changes == null) HLog.e("[Hchat:LinkParse] 数据库监听不可用") else {
            runCatching { changes.install() }.onFailure { HLog.e("[Hchat:LinkParse] 数据库监听安装失败", it) }
            if (!changes.isInstalled) HLog.e("[Hchat:LinkParse] 数据库监听未就绪")
            val subscription = changes.subscribe(::onChange)
            if (subscription == null) HLog.e("[Hchat:LinkParse] 数据库订阅失败") else {
                track(subscription)
                info("[Hchat:LinkParse] 数据库订阅已注册")
            }
        }
    }

    fun destroy() {
        stopped = true
        menu.destroy()
        main.removeCallbacksAndMessages(null)
        executor.shutdownNow()
        cleaner.shutdownNow()
        synchronized(pending) { pending.clear() }
        pendingUploads.clear()
    }

    private fun onChange(change: WeChatMessageChangeApi.MessageChange) {
        if ((!change.isInsert() && !change.isUpdate()) ||
            (!settings.enabled() && pendingUploads.isEmpty())
        ) return
        observeUploadCompletion(change)
        val values = change.databaseChange?.values
        val status = if (values?.containsKey("status") == true) runCatching { values.getAsInteger("status") }.getOrNull() else null
        val message = change.message ?: run {
            if (status == 2) HLog.e("[Hchat:LinkParse] 消息字段不可用")
            return
        }
        if (!LinkParseEntryPolicy.acceptDatabase(change.isInsert, change.isUpdate, message.isOutgoing(), message.status, status)) return
        handleMessage(message)
    }

    @Synchronized
    private fun installMessageWriteHook(): Boolean {
        if (stopped) return false
        if (messageWriteHookInstalled) return true
        val runtimeKey = DexMethodCache.runtimeKey(host, context.hostClassLoader())
        if (runtimeKey.isBlank()) { HLog.e("[Hchat:LinkParse] 消息写入定位缓存不可用"); return false }
        val cached = DexMethodCache.load(methodPrefs, runtimeKey, context.hostClassLoader(), CACHE_MESSAGE_WRITE)
            ?.takeIf(::isMessageWriteMethod)
        val method = cached ?: findMessageWriteMethod()
        if (method == null) {
            DexMethodCache.clear(methodPrefs, runtimeKey, CACHE_MESSAGE_WRITE)
            HLog.e("[Hchat:LinkParse] 消息写入定位不可用")
            return false
        }
        if (cached == null) DexMethodCache.save(methodPrefs, runtimeKey, CACHE_MESSAGE_WRITE, method)
        HookRegistry.get().hook(method, object : XC_MethodHook() {
            override fun beforeHookedMethod(param: MethodHookParam) {
                if (stopped) return
                runCatching {
                    LinkParseWriteGate.capture(settings.enabled(), param.args)?.let {
                        param.setObjectExtra(WRITE_CAPTURE_KEY, it)
                    }
                }.onFailure { HLog.e("[Hchat:LinkParse] 消息写入捕获失败", it) }
            }

            override fun afterHookedMethod(param: MethodHookParam) {
                if (param.hasThrowable() || stopped) return
                runCatching {
                    val capture = param.getObjectExtra(WRITE_CAPTURE_KEY) as? LinkParseWriteGate.Capture ?: return
                    LinkParseWriteGate.observe(
                        result = (param.result as? Number)?.toInt(),
                        capture = capture,
                        lookup = { id -> WeChatApis.message().store()?.getMessageById(id) },
                        accept = ::handleMessage,
                        onError = { HLog.e("[Hchat:LinkParse] 消息写入观察失败") }
                    )
                }.onFailure { HLog.e("[Hchat:LinkParse] 消息写入观察失败", it) }
            }
        })
        messageWriteHookInstalled = true
        info("[Hchat:LinkParse] 消息写入观察已安装")
        return true
    }

    private fun findMessageWriteMethod(): Method? {
        val classes = context.dexBridgeHolder().findClassesByStrings(
            "CREATE INDEX IF NOT EXISTS messageSendCreateTimeIndex ON message ( status,isSend,createTime )"
        ).mapNotNull { runCatching { context.hostClassLoader().loadClass(it) }.getOrNull() }.distinct()
        val candidates = classes.flatMap { cls -> cls.declaredMethods.filter(::isMessageWriteMethod) }
        return candidates.singleOrNull()
    }

    private fun isMessageWriteMethod(method: Method): Boolean {
        val p = method.parameterTypes
        return p.size == 3 && p[0] == Long::class.javaPrimitiveType && p[2] == Boolean::class.javaPrimitiveType &&
            method.returnType == Int::class.javaPrimitiveType &&
            KavaReflector.findFieldRecursive(p[1], "field_status") != null &&
            KavaReflector.findFieldRecursive(p[1], "field_isSend") != null
    }

    private fun handleMessage(message: WeChatMessage) {
        if (stopped || !settings.enabled() || !settings.mediaRules().anyAutomatic()) return
        val timestamp = LinkParseMessageGate.eligibleTime(message, System.currentTimeMillis()) ?: return
        val group = message.isGroupChat()
        val outgoing = message.isOutgoing()
        val self = if (group && !outgoing && settings.groupAtMeOnly()) {
            WeChatApis.contact().account()?.selfWxId().orEmpty()
        } else ""
        val atMe = self.isNotEmpty() && message.isAtMe(self)
        val content = message.bodyContent()
        info("[Hchat:LinkParse] 收到数据库文本")
        val match = WorkLinkMatcher.find(content, settings::enabled) ?: run {
            info(
                "[Hchat:LinkParse] 未识别作品链接 chars=${content.length} " +
                    "has_http=${content.contains("http", true)} has_douyin=${content.contains("douyin", true)}"
            )
            return
        }
        if (!settings.allows(match.platform, message.talker, group, outgoing, atMe)) {
            info("[Hchat:LinkParse] 设置拒绝触发")
            return
        }
        val key = key(message.talker, message.msgId)
        submit(
            message.talker,
            match,
            group,
            outgoing,
            atMe,
            key,
            timestamp + LinkParseMessageGate.MAX_AGE + LinkParseMessageGate.FUTURE_TOLERANCE,
            SystemClock.elapsedRealtime()
        )
    }

    private fun submit(
        talker: String,
        match: WorkLinkMatcher.Match,
        group: Boolean,
        outgoing: Boolean,
        atMe: Boolean,
        key: String?,
        expiry: Long,
        enqueuedAt: Long,
        action: LinkParseAction = LinkParseAction.AUTO
    ) {
        if (key != null) synchronized(pending) {
            if (stopped) return
            if (!pending.add(key)) {
                failure(action, "该消息正在解析")
                return
            }
        }
        try {
            executor.execute {
                try {
                    if (!stopped && (action != LinkParseAction.AUTO || key == null || claims.claim(key, expiry, System.currentTimeMillis()))) {
                        val queueWaitMs = (SystemClock.elapsedRealtime() - enqueuedAt).coerceAtLeast(0L)
                        process(talker, match, group, outgoing, atMe, enqueuedAt, queueWaitMs, action)
                    }
                } catch (error: Throwable) {
                    failure(action, "解析处理失败")
                    HLog.e("[Hchat:LinkParse] 处理异常", error)
                } finally {
                    if (key != null) synchronized(pending) { pending.remove(key) }
                }
            }
        } catch (_: RejectedExecutionException) {
            if (key != null) synchronized(pending) { pending.remove(key) }
            failure(action, "解析队列已满，请稍后重试")
            HLog.e("[Hchat:LinkParse] 队列已满")
        }
    }

    private fun process(
        talker: String,
        match: WorkLinkMatcher.Match,
        group: Boolean,
        outgoing: Boolean,
        atMe: Boolean,
        enqueuedAt: Long,
        queueWaitMs: Long,
        action: LinkParseAction
    ) {
        fun allowed() = permitted(action, match, talker, group, outgoing, atMe)
        if (!allowed()) return
        val dir = File(host.cacheDir, CACHE_DIR)
        if ((!dir.isDirectory && !dir.mkdirs()) || !dir.canWrite()) {
            failure(action, "解析缓存目录不可用")
            return
        }
        cleanup(dir)
        if ((dir.listFiles()?.sumOf { it.length().coerceAtLeast(0) } ?: 0L) > MAX_CACHE_BYTES - MAX_VIDEO_BYTES) {
            failure(action, "解析缓存空间不足")
            return
        }
        val resolveStart = SystemClock.elapsedRealtime()
        val rules = settings.mediaRules()
        val wantsVideo = rules.sendVideo(action) || rules.sendAudio(action)
        val extended = match.platform == WorkLinkMatcher.Platform.EXTERNAL
        if (extended && !wantsVideo) return
        for (source in 0..2) {
            if (!allowed()) return
            val resolved = when (source) {
                0 -> if (wantsVideo && settings.useKit9()) client.aggregate(match, true) else null
                1 -> if (wantsVideo && settings.useGy()) client.aggregate(match, false) else null
                else -> if (!extended) client.resolve(match) else null
            } ?: continue
            if (!allowed()) return
            val resolveMs = (SystemClock.elapsedRealtime() - resolveStart).coerceAtLeast(0L)
            when (resolved) {
                is WorkResolution.Video -> {
                    if (!wantsVideo) return
                    var retry = false
                    processVideo(talker, match, enqueuedAt, queueWaitMs, resolveMs, resolved.candidates,
                        dir, action, rules, ::allowed) { retry = true }
                    if (!retry) return
                }
                is WorkResolution.Gallery -> {
                    if (rules.sendGallery(action)) {
                        processGallery(talker, match, group, outgoing, atMe, enqueuedAt, queueWaitMs, resolveMs, resolved.images, dir)
                    } else failure(action, "该作品是图集，没有可解析的视频音轨")
                    return
                }
            }
        }
        failure(action, "作品解析或下载失败，请检查链接及解析源")
        HLog.e("[Hchat:LinkParse] 解析源不可用 platform=${match.platform}")
    }

    private fun processVideo(
        talker: String,
        match: WorkLinkMatcher.Match,
        enqueuedAt: Long,
        queueWaitMs: Long,
        resolveMs: Long,
        urls: List<String>,
        dir: File,
        action: LinkParseAction,
        rules: LinkParseMediaRules,
        allowed: () -> Boolean,
        onDownloadFailure: () -> Unit
    ) {
        val target = File(dir, "video_${System.currentTimeMillis()}_${System.nanoTime()}.mp4")
        val silk = File(dir, target.nameWithoutExtension + ".silk")
        var submitted = false
        fun videoAllowed() = rules.sendVideo(action) && allowed() && settings.mediaRules().sendVideo(action)
        fun audioAllowed() = rules.sendAudio(action) && allowed() && settings.mediaRules().sendAudio(action)
        try {
            val downloadStart = SystemClock.elapsedRealtime()
            var downloaded = false
            for (url in urls) {
                if (!videoAllowed() && !audioAllowed()) return
                if (client.download(url, match.platform, target)) {
                    downloaded = true
                    break
                }
            }
            val downloadMs = (SystemClock.elapsedRealtime() - downloadStart).coerceAtLeast(0L)
            if (!downloaded || !target.isFile || target.length() !in 1L..MAX_VIDEO_BYTES) {
                onDownloadFailure()
                HLog.e("[Hchat:LinkParse] 视频下载失败 platform=${match.platform}")
                return
            }
            // Encode before upload: a video completion notification may delete the MP4 immediately.
            val audioReady = audioAllowed() && runCatching {
                val code = audioBridge.mp4ToSilk(target.absolutePath, silk.absolutePath, AudioTransformBridge.DEFAULT_HZ)
                if (code != 0 || !silk.isFile || silk.length() <= 0L) {
                    HLog.e("[Hchat:LinkParse] 音频转换失败 code=$code")
                    false
                } else true
            }.onFailure { HLog.e("[Hchat:LinkParse] 音频转换异常", it) }.getOrDefault(false)
            if (!audioReady && audioAllowed()) failure(action, "无可用音轨或音频转换失败")
            if (videoAllowed()) {
                submitted = submitVideo(talker, match, target, enqueuedAt, queueWaitMs, resolveMs,
                    downloadMs, action, ::videoAllowed)
            }
            if (audioReady && audioAllowed()) {
                val accepted = runCatching {
                    WeChatApis.media()?.voices()?.send(talker, silk.absolutePath) == true
                }.onFailure { HLog.e("[Hchat:LinkParse] 语音发送异常", it) }.getOrDefault(false)
                if (!accepted) {
                    HLog.e("[Hchat:LinkParse] 语音提交失败")
                    failure(action, "语音发送失败")
                } else if (action == LinkParseAction.AUDIO) notice("语音已提交发送")
            }
            if (submitted && action == LinkParseAction.VIDEO) notice("视频已提交发送")
        } finally {
            silk.delete()
            if (!submitted) target.delete()
        }
    }

    private fun submitVideo(
        talker: String, match: WorkLinkMatcher.Match, target: File,
        enqueuedAt: Long, queueWaitMs: Long, resolveMs: Long, downloadMs: Long,
        action: LinkParseAction, allowed: () -> Boolean
    ): Boolean {
        var submitted = false
        var tracked: PendingUpload? = null
        try {
            val bytes = target.length()
            val metadata = readVideoMetadata(target)
            val rate = if (downloadMs > 0) bytes.toDouble() / 1024.0 / (downloadMs / 1000.0) else 0.0
            info(
                "[Hchat:LinkParse] timing media=video platform=${match.platform} queue_ms=$queueWaitMs " +
                    "resolve_ms=$resolveMs download_ms=$downloadMs bytes=$bytes avg_kib_s=${String.format(Locale.US, "%.1f", rate)} " +
                    "width=${metadata.width} height=${metadata.height} rotation=${metadata.rotation} codec=${metadata.codec} duration_ms=${metadata.durationMs}"
            )

            val videos = WeChatApis.media()?.videos() ?: run {
                failure(action, "视频发送接口不可用")
                HLog.e("[Hchat:LinkParse] 发送接口不可用")
                return false
            }
            val digestStart = SystemClock.elapsedRealtime()
            val fileMd5 = md5File(target)
            val digestMs = (SystemClock.elapsedRealtime() - digestStart).coerceAtLeast(0L)
            if (!allowed()) return false
            val taskId = nextTaskId.incrementAndGet()
            tracked = fileMd5?.let { registerUpload(talker, UploadKind.VIDEO, it, taskId, enqueuedAt, target) }
            val submitStart = SystemClock.elapsedRealtime()
            submitted = videos.canSendSilently() && videos.send(talker, target.absolutePath)
            val submitMs = (SystemClock.elapsedRealtime() - submitStart).coerceAtLeast(0L)
            info(
                "[Hchat:LinkParse] timing send_submit media=video platform=${match.platform} " +
                    "submit_ms=$submitMs digest_ms=$digestMs accepted=$submitted bytes=$bytes task=$taskId"
            )
            if (!submitted) {
                tracked?.let(::removeUpload)
                failure(action, "视频发送失败")
                HLog.e("[Hchat:LinkParse] 发送失败")
            }
        } catch (error: Throwable) {
            if (!submitted) tracked?.let(::removeUpload)
            HLog.e("[Hchat:LinkParse] 视频提交异常", error)
            if (!submitted) failure(action, "视频提交异常")
        }
        return submitted
    }

    private fun processGallery(
        talker: String,
        match: WorkLinkMatcher.Match,
        group: Boolean,
        outgoing: Boolean,
        atMe: Boolean,
        enqueuedAt: Long,
        queueWaitMs: Long,
        resolveMs: Long,
        sources: List<WorkImageSource>,
        dir: File
    ) {
        if (!LinkParseGallerySupport.isVerified(match.platform)) {
            info("[Hchat:LinkParse] 图集发送未验收 platform=${match.platform}")
            return
        }
        if (sources.isEmpty() || sources.size > WorkImageExtractor.MAX_IMAGES) return
        val images = ArrayList<DownloadedWorkImage>(sources.size)
        var totalBytes = 0L
        var submittedCount = 0
        try {
            val downloadStart = SystemClock.elapsedRealtime()
            for ((index, source) in sources.withIndex()) {
                if (stopped || !settings.mediaRules().gallery || !settings.allows(match.platform, talker, group, outgoing, atMe)) return
                val base = File(dir, "image_${System.currentTimeMillis()}_${System.nanoTime()}_$index")
                val downloaded = imageClient.download(source, match.platform, base) ?: run {
                    HLog.e("[Hchat:LinkParse] 图集下载失败 platform=${match.platform} index=${index + 1}")
                    return
                }
                totalBytes += downloaded.bytes
                if (totalBytes > MAX_GALLERY_BYTES) {
                    downloaded.file.delete()
                    HLog.e("[Hchat:LinkParse] 图集超出字节上限 platform=${match.platform}")
                    return
                }
                images += downloaded
            }
            val downloadMs = (SystemClock.elapsedRealtime() - downloadStart).coerceAtLeast(0L)
            val rate = if (downloadMs > 0) totalBytes.toDouble() / 1024.0 / (downloadMs / 1000.0) else 0.0
            info(
                "[Hchat:LinkParse] timing media=gallery platform=${match.platform} queue_ms=$queueWaitMs " +
                    "resolve_ms=$resolveMs download_ms=$downloadMs images=${images.size} bytes=$totalBytes " +
                    "avg_kib_s=${String.format(Locale.US, "%.1f", rate)}"
            )
            if (stopped || !settings.mediaRules().gallery || !settings.allows(match.platform, talker, group, outgoing, atMe)) return
            val imageApi = WeChatApis.media()?.images() ?: run { HLog.e("[Hchat:LinkParse] 图片发送接口不可用"); return }
            if (!imageApi.canSendSilently()) { HLog.e("[Hchat:LinkParse] 图片发送接口未就绪"); return }

            for ((index, image) in images.withIndex()) {
                if (stopped || !settings.mediaRules().gallery || !settings.allows(match.platform, talker, group, outgoing, atMe)) return
                val digestStart = SystemClock.elapsedRealtime()
                val fileMd5 = md5File(image.file)
                val digestMs = (SystemClock.elapsedRealtime() - digestStart).coerceAtLeast(0L)
                val taskId = nextTaskId.incrementAndGet()
                val tracked = fileMd5?.let { registerUpload(talker, UploadKind.IMAGE, it, taskId, enqueuedAt, image.file) }
                val submitStart = SystemClock.elapsedRealtime()
                val accepted = imageApi.sendOriginal(talker, image.file.absolutePath)
                val submitMs = (SystemClock.elapsedRealtime() - submitStart).coerceAtLeast(0L)
                info(
                    "[Hchat:LinkParse] timing send_submit media=image platform=${match.platform} " +
                        "index=${index + 1}/${images.size} format=${image.format} bytes=${image.bytes} " +
                        "submit_ms=$submitMs digest_ms=$digestMs accepted=$accepted task=$taskId"
                )
                if (!accepted) {
                    tracked?.let(::removeUpload)
                    HLog.e("[Hchat:LinkParse] 图片发送失败 platform=${match.platform} index=${index + 1}")
                    return
                }
                submittedCount++
                if (index < images.lastIndex) Thread.sleep(300)
            }
        } finally {
            // Accepted images remain available to WeChat's asynchronous sender; unsent files are removed now.
            images.drop(submittedCount).forEach { image -> if (image.file.exists()) image.file.delete() }
        }
    }

    private fun readVideoMetadata(file: File): VideoMetadata {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            VideoMetadata(
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L,
                width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0,
                height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0,
                rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0,
                codec = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE).orEmpty().ifBlank { "unknown" }
            )
        } catch (_: Throwable) {
            VideoMetadata(0L, 0, 0, 0, "unknown")
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun registerUpload(
        talker: String,
        kind: UploadKind,
        fileMd5: String,
        taskId: Long,
        enqueuedAt: Long,
        file: File
    ): PendingUpload? {
        val digest = fileMd5.lowercase(Locale.ROOT).takeIf { it.matches(Regex("[a-f0-9]{32}")) } ?: return null
        val key = uploadKey(talker, kind, digest)
        val upload = PendingUpload(taskId, kind, enqueuedAt, SystemClock.elapsedRealtime(), file)
        pendingUploads.computeIfAbsent(key) { ConcurrentLinkedDeque() }.addLast(upload)
        return upload
    }

    private fun removeUpload(upload: PendingUpload) {
        for ((key, queue) in pendingUploads.entries) {
            queue.remove(upload)
            if (queue.isEmpty()) pendingUploads.remove(key, queue)
        }
    }

    private fun observeUploadCompletion(change: WeChatMessageChangeApi.MessageChange) {
        if (!change.isUpdate()) return
        val message = change.message ?: return
        if (!message.isOutgoing()) return
        val statusFromChange = change.databaseChange?.values?.let { values ->
            if (values.containsKey("status")) runCatching { values.getAsInteger("status") }.getOrNull() else null
        }
        val status = statusFromChange ?: message.status
        if (status != 2 && status != 5) return
        val kind: UploadKind
        val digests: List<String>
        when {
            message.isVideo() || message.type == 62 -> {
                kind = UploadKind.VIDEO
                val video = message.getVideoMsg() ?: return
                digests = listOf(video.md5, video.newMd5)
            }
            message.isImage() -> {
                kind = UploadKind.IMAGE
                digests = listOf(message.getImageMsg()?.md5.orEmpty())
            }
            else -> return
        }
        val upload = digests.asSequence()
            .filter { it.isNotBlank() }
            .map { uploadKey(message.talker, kind, it.lowercase(Locale.ROOT)) }
            .mapNotNull { key ->
                val queue = pendingUploads[key] ?: return@mapNotNull null
                val first = queue.pollFirst() ?: return@mapNotNull null
                if (queue.isEmpty()) pendingUploads.remove(key, queue)
                first
            }
            .firstOrNull() ?: return
        val result = if (status == 2) "success" else "failed"
        val elapsed = (SystemClock.elapsedRealtime() - upload.createdAt).coerceAtLeast(0L)
        val totalElapsed = (SystemClock.elapsedRealtime() - upload.enqueuedAt).coerceAtLeast(0L)
        info(
            "[Hchat:LinkParse] timing send_complete media=${kind.label} result=$result " +
                "after_submit_ms=$elapsed total_ms=$totalElapsed task=${upload.taskId}"
        )
        if (status == 5 && upload.file.exists()) upload.file.delete()
    }

    private fun cleanupPendingUploads() {
        val now = SystemClock.elapsedRealtime()
        for ((key, queue) in pendingUploads.entries) {
            queue.removeIf { now - it.createdAt > CACHE_TTL }
            if (queue.isEmpty()) pendingUploads.remove(key, queue)
        }
    }

    private fun cleanup(dir: File) {
        val cutoff = System.currentTimeMillis() - CACHE_TTL
        dir.listFiles()?.forEach { file ->
            if (file.isFile && (file.name.startsWith("video_") || file.name.startsWith("image_")) &&
                file.lastModified() in 1 until cutoff) file.delete()
        }
    }

    private fun uploadKey(talker: String, kind: UploadKind, digest: String): String =
        sha256("${kind.label}\u0000$talker\u0000$digest")

    private fun md5File(file: File): String? = runCatching {
        val digest = MessageDigest.getInstance("MD5")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    private fun info(message: String) {
        Log.i("Hchat", message)
    }

    private fun key(talker: String, id: Long): String = MessageDigest.getInstance("SHA-256")
        .digest("$talker\u0000$id".toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    companion object {
        private const val HISTORY_PREFS = "Hchat_link_parse_history"
        private const val METHOD_CACHE_PREFS = "Hchat_link_parse_method_cache"
        private const val CACHE_MESSAGE_WRITE = "message_write_v1"
        private const val WRITE_CAPTURE_KEY = "com.aeonlab.toolkit.link_parse.message_write_capture"
        private const val CACHE_DIR = "Hchat_link_parse"
        private const val CACHE_TTL = 6 * 60 * 60 * 1000L
        private const val MAX_CACHE_BYTES = 256L * 1024 * 1024
        private const val MAX_VIDEO_BYTES = 50L * 1024 * 1024
        private const val MAX_GALLERY_BYTES = 40L * 1024 * 1024
    }
}
