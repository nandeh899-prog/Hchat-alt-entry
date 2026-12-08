package com.aeonlab.toolkit.hooks.items.keywordreply

import java.io.File
import java.util.Locale
import java.util.Properties
import com.aeonlab.toolkit.hooks.items.scheduledtask.ScheduledEmojiSource

/** 表情作为正文前的附加交付，失败不影响正文。 */
internal class KeywordReplyEmoji(
    config: Properties,
    private val root: File,
    private val classify: (KeywordReplyBotDispatcher.Request, () -> Boolean) -> String,
    private val sendText: (KeywordReplyPolicy.Input, String, () -> Boolean) -> Boolean,
    private val sendImage: (KeywordReplyPolicy.Input, String, () -> Boolean) -> Boolean,
    private val failure: (Throwable) -> Unit,
    private val random: (Int) -> Int = { java.util.concurrent.ThreadLocalRandom.current().nextInt(it) }
) {
    private val enabled = config.getProperty("rai_enable_emoji_plugin", "false").equals("true", true)
    private val native = config.getProperty("rai_emoji_wx_native", "false").equals("true", true)
    private val probability = (config.getProperty("rai_emoji_probability", "30").toIntOrNull() ?: 30).coerceIn(0, 100)

    fun send(request: KeywordReplyBotDispatcher.Request, valid: () -> Boolean) {
        if (!enabled || request.direct || !valid() || random(100) >= probability) return
        try {
            val category = category(classify(request, valid)) ?: return
            if (!valid()) return
            val characters = CHARS.getValue(category)
            if (native && random(2) == 0) {
                if (!valid()) return
                if (sendText(request.input, characters[random(characters.size)], valid)) return
            }
            if (!valid()) return
            val bytes = runCatching {
                val image = ScheduledEmojiSource.search(searchKeyword(category), 1) { !valid() }.items.firstOrNull()
                image?.let { ScheduledEmojiSource.thumbnail(it.url) { !valid() } }
            }.onFailure { if (valid()) failure(it) }.getOrNull()
            if (bytes != null && bytes.isNotEmpty() && valid()) {
                root.mkdirs()
                val temp = File.createTempFile("keyword-emoji-", ".img", root)
                try {
                    temp.outputStream().use { it.write(bytes) }
                    if (valid() && sendImage(request.input, temp.absolutePath, valid)) return
                } finally { temp.delete() }
            }
            val directory = File(root, category)
            val canonical = directory.canonicalFile
            if (canonical.parentFile != root.canonicalFile) return
            val files = directory.listFiles()?.filter {
                it.isFile && it.canRead() && it.canonicalFile.parentFile == canonical &&
                    KeywordReplyMedia.detect(it) in setOf(KeywordReplyMedia.Kind.IMAGE, KeywordReplyMedia.Kind.GIF)
            }.orEmpty()
            if (files.isEmpty() || !valid()) return
            sendImage(request.input, files[random(files.size)].absolutePath, valid)
        } catch (error: Exception) { failure(error) }
    }

companion object {
        val CHARS = linkedMapOf(
            "angry" to listOf("\uD83D\uDE21", "\uD83D\uDE20", "\uD83D\uDCA2", "\uD83D\uDE24"),
            "confused" to listOf("\uD83D\uDE15", "\uD83E\uDD14", "\uD83D\uDE35", "\uD83E\uDD28"),
            "evasive" to listOf("\uD83D\uDE05", "\uD83D\uDE48", "\uD83D\uDE36", "\uD83D\uDE33"),
            "happy" to listOf("\uD83D\uDE04", "\uD83D\uDE01", "\uD83C\uDF89", "\uD83E\uDD17"),
            "loved" to listOf("\uD83D\uDE0D", "\uD83E\uDD70", "\u2764\uFE0F", "\uD83D\uDE18"),
            "reminded" to listOf("\uD83D\uDE0F", "\uD83D\uDE0C", "\uD83D\uDC4D", "\uD83E\uDD2D"),
            "sad" to listOf("\uD83D\uDE22", "\uD83D\uDE2D", "\uD83D\uDC94", "\uD83E\uDD7A"),
            "surprised" to listOf("\uD83D\uDE32", "\uD83D\uDE31", "\uD83E\uDD29", "\uD83D\uDE2E"),
            "tired" to listOf("\uD83D\uDE2A", "\uD83E\uDD71", "\uD83D\uDE34", "\uD83D\uDE2B")
        )
        private val aliases = linkedMapOf(
            "happy" to listOf("\u5F00\u5FC3", "\u9AD8\u5174", "\u5FEB\u4E50", "\u559C\u60A6", "\u5174\u594B", "\u54C8\u54C8"),
            "angry" to listOf("\u751F\u6C14", "\u6124\u6012", "\u706B\u5927", "\u6C14", "\u607C\u6012"),
            "sad" to listOf("\u96BE\u8FC7", "\u4F24\u5FC3", "\u60B2\u4F24", "\u59D4\u5C48", "\u54ED"),
            "confused" to listOf("\u56F0\u60D1", "\u7591\u60D1", "\u61F5\u903C", "\u641E\u4E0D\u61C2"),
            "surprised" to listOf("\u60CA\u8BB6", "\u9707\u60CA", "\u5403\u60CA", "\u5413"),
            "loved" to listOf("\u7231", "\u559C\u6B22", "\u5FC3\u52A8", "\u751C\u871C"),
            "evasive" to listOf("\u5C34\u5C2C", "\u5BB3\u7F9E", "\u4E0D\u597D\u610F\u601D", "\u9003\u907F"),
            "reminded" to listOf("\u63D0\u9192", "\u65E0\u8BED", "\u65E0\u5948", "\u767D\u773C"),
            "tired" to listOf("\u7D2F", "\u75B2\u60EB", "\u56F0", "\u4E4F\u529B")
        )

        fun searchKeyword(category: String): String = aliases[category]?.firstOrNull() ?: category
        /** 中文情绪词优先，其次接受模型直接返回的英文分类；其余一律视为无情绪。 */
        fun category(value: String): String? {
            val clean = value.substringAfterLast("</think>").trim()
            if (clean.isEmpty()) return null
            aliases.entries.firstOrNull { (_, words) -> words.any(clean::contains) }?.let { return it.key }
            val english = clean.lowercase(Locale.ROOT).replace(Regex("[^a-z]"), "")
            return english.takeIf { it in CHARS }
        }
    }
}
