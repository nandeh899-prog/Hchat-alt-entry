package com.aeonlab.toolkit.hooks.items.theme

import android.content.Context
import android.graphics.BitmapFactory
import android.util.Base64
import com.aeonlab.toolkit.hooks.items.chattime.ChatTimeStyleSettings
import com.aeonlab.toolkit.hooks.items.hideavatar.HideChatAvatarSettings
import com.aeonlab.toolkit.hooks.items.hometextcolor.HomeTextColorSettings
import com.aeonlab.toolkit.hooks.items.messagebubble.MessageBubbleSettings
import com.aeonlab.toolkit.hooks.items.messagebubble.MessageBubbleSlot
import com.aeonlab.toolkit.hooks.items.messagetextcolor.MessageTextColorSettings
import com.aeonlab.toolkit.hooks.items.roundavatar.RoundAvatarSettings
import com.aeonlab.toolkit.preferences.AeonLabStorage
import org.json.JSONObject
import java.io.File

/**
 * 美化主题附带的外观项：消息气泡、消息文本颜色、首页文字颜色、会话时间样式、
 * 圆形头像、隐藏头像。只导出白名单内的配置键与气泡图片，不包含密钥、任意路径或其它模块配置。
 */
internal object ThemeAppearance {
    private data class Entry(val id: String, val prefs: String, val keys: Set<String>)

    private val entries = listOf(
        Entry(
            "message_bubble",
            MessageBubbleSettings.PREFS_NAME,
            setOf(MessageBubbleSettings.KEY_ENABLE, MessageBubbleSettings.KEY_SEPARATE_DARK_MODE)
        ),
        Entry(
            "message_text_color",
            MessageTextColorSettings.PREFS_NAME,
            setOf(
                MessageTextColorSettings.KEY_ENABLE,
                MessageTextColorSettings.KEY_LEFT_LIGHT_COLOR,
                MessageTextColorSettings.KEY_RIGHT_LIGHT_COLOR,
                MessageTextColorSettings.KEY_LEFT_DARK_COLOR,
                MessageTextColorSettings.KEY_RIGHT_DARK_COLOR
            )
        ),
        Entry(
            "home_text_color",
            HomeTextColorSettings.PREFS_NAME,
            setOf(
                HomeTextColorSettings.KEY_ENABLE,
                HomeTextColorSettings.KEY_TITLE_COLOR,
                HomeTextColorSettings.KEY_SUBTITLE_COLOR
            )
        ),
        Entry(
            "chat_time_style",
            ChatTimeStyleSettings.PREFS_NAME,
            setOf(
                ChatTimeStyleSettings.KEY_ENABLE,
                ChatTimeStyleSettings.KEY_MODE,
                ChatTimeStyleSettings.KEY_TIME_FORMAT
            )
        ),
        Entry(
            "round_avatar",
            RoundAvatarSettings.PREFS_NAME,
            setOf(RoundAvatarSettings.KEY_ENABLE, RoundAvatarSettings.KEY_RADIUS_FACTOR)
        ),
        Entry(
            "hide_chat_avatar",
            HideChatAvatarSettings.PREFS_NAME,
            setOf(HideChatAvatarSettings.KEY_HIDE_SELF, HideChatAvatarSettings.KEY_HIDE_OTHER)
        )
    )

    private const val GLOBAL_PREFS = "AeonLab_global_config"
    private const val BUBBLE_DIR = "message_bubbles"
    private const val MAX_IMAGE = 32 * 1024 * 1024
    private const val MAX_TOTAL = 48 * 1024 * 1024

    fun export(context: Context): JSONObject {
        val out = JSONObject()
        val global = AeonLabStorage.preferences(context, GLOBAL_PREFS)
        entries.forEach { entry ->
            val values = JSONObject()
            AeonLabStorage.preferences(context, entry.prefs).all.forEach { (key, value) ->
                if (key in entry.keys && value != null) {
                    values.put(
                        key,
                        JSONObject()
                            .put("type", typeName(value))
                            .put("value", value)
                    )
                }
            }
            out.put(
                entry.id,
                JSONObject()
                    .put("enabled", global.getBoolean(entry.id + "_enabled", true))
                    .put("values", values)
            )
        }
        val images = JSONObject()
        var total = 0L
        MessageBubbleSlot.values().forEach { slot ->
            val file = File(File(AeonLabStorage.storageDir(context), BUBBLE_DIR), slot.fileName)
            if (file.isFile && file.length() > 0L) {
                require(file.length() <= MAX_IMAGE) { "气泡图片 ${slot.displayName} 超过 32 MB" }
                total += file.length()
                require(total <= MAX_TOTAL) { "气泡图片合计超过 48 MB，请精简后导出" }
                images.put(slot.name, Base64.encodeToString(file.readBytes(), Base64.NO_WRAP))
            }
        }
        return out.put("bubbleImages", images)
    }

    private fun typeName(value: Any): String = when (value) {
        is Boolean -> "boolean"
        is Int -> "int"
        is Long -> "long"
        is Float -> "float"
        else -> "string"
    }

    /** 只校验，不写任何设置；校验失败时导入不会留下半套配置。 */
    fun validate(block: JSONObject) {
        entries.forEach { entry ->
            if (!block.has(entry.id)) return@forEach
            val item = block.getJSONObject(entry.id)
            require(item.get("enabled") is Boolean) { "外观开关类型错误: ${entry.id}" }
            val values = item.getJSONObject("values")
            values.keys().forEach { key ->
                require(key in entry.keys) { "未知外观配置项: $key" }
                val value = values.getJSONObject(key)
                val raw = value.get("value")
                val expected = when (key) {
                    RoundAvatarSettings.KEY_RADIUS_FACTOR -> "float"
                    MessageTextColorSettings.KEY_LEFT_LIGHT_COLOR, MessageTextColorSettings.KEY_RIGHT_LIGHT_COLOR,
                    MessageTextColorSettings.KEY_LEFT_DARK_COLOR, MessageTextColorSettings.KEY_RIGHT_DARK_COLOR,
                    HomeTextColorSettings.KEY_TITLE_COLOR, HomeTextColorSettings.KEY_SUBTITLE_COLOR,
                    ChatTimeStyleSettings.KEY_MODE, ChatTimeStyleSettings.KEY_TIME_FORMAT -> "string"
                    else -> "boolean"
                }
                require(value.getString("type") == expected) { "外观配置类型与设置不符: $key" }
                val ok = when (value.getString("type")) {
                    "boolean" -> raw is Boolean
                    "int" -> raw is Number && raw.toDouble() == raw.toInt().toDouble()
                    "long" -> raw is Number && raw.toDouble() == raw.toLong().toDouble()
                    "float" -> raw is Number && raw.toFloat().isFinite()
                    "string" -> raw is String && raw.length <= 8192
                    else -> false
                }
                require(ok) { "外观配置值类型错误: $key" }
            }
        }
        val images = block.optJSONObject("bubbleImages") ?: return
        var total = 0L
        images.keys().forEach { name ->
            require(MessageBubbleSlot.values().any { it.name == name }) { "未知气泡图片: $name" }
            val encoded = images.getString(name)
            require(encoded.length <= MAX_IMAGE * 4L / 3 + 8) { "气泡图片过大: $name" }
            val data = Base64.decode(encoded, Base64.DEFAULT)
            require(data.size in 1..MAX_IMAGE) { "气泡图片为空或过大: $name" }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
            require(
                bounds.outWidth in 1..16384 && bounds.outHeight in 1..16384 &&
                    bounds.outWidth.toLong() * bounds.outHeight <= 32_000_000L
            ) { "无效气泡图片: $name" }
            total += data.size
            require(total <= MAX_TOTAL) { "气泡素材合计超过 48 MB" }
        }
    }

    /** 旧主题没有 appearance 节点时保持当前外观设置不变。 */
    fun apply(context: Context, json: String?) {
        if (json == null) return
        val block = JSONObject(json)
        validate(block)
        val global = AeonLabStorage.preferences(context, GLOBAL_PREFS)
        val globalEditor = global.edit()
        entries.forEach { entry ->
            if (!block.has(entry.id)) return@forEach
            val item = block.getJSONObject(entry.id)
            globalEditor.putBoolean(entry.id + "_enabled", item.getBoolean("enabled"))
            val editor = AeonLabStorage.preferences(context, entry.prefs).edit()
            entry.keys.forEach { editor.remove(it) }
            val values = item.getJSONObject("values")
            values.keys().forEach { key ->
                val value = values.getJSONObject(key)
                val raw = value.get("value")
                when (value.getString("type")) {
                    "boolean" -> editor.putBoolean(key, raw as Boolean)
                    "int" -> editor.putInt(key, (raw as Number).toInt())
                    "long" -> editor.putLong(key, (raw as Number).toLong())
                    "float" -> editor.putFloat(key, (raw as Number).toFloat())
                    "string" -> editor.putString(key, raw as String)
                }
            }
            editor.apply()
        }
        globalEditor.apply()
        val images = block.optJSONObject("bubbleImages") ?: return
        val dir = File(AeonLabStorage.storageDir(context), BUBBLE_DIR).apply {
            check(isDirectory || mkdirs()) { "无法创建气泡图片目录" }
        }
        MessageBubbleSlot.values().forEach { slot ->
            if (!images.has(slot.name)) {
                com.aeonlab.toolkit.hooks.items.messagebubble.MessageBubbleStore.remove(context, slot)
                return@forEach
            }
            val data = Base64.decode(images.getString(slot.name), Base64.DEFAULT)
            val target = File(dir, slot.fileName)
            val temp = File(dir, slot.fileName + ".theme.tmp")
            try {
                temp.writeBytes(data)
                check(temp.renameTo(target)) { "气泡图片写入失败: ${slot.displayName}" }
            } finally {
                if (temp.exists()) temp.delete()
            }
        }
    }
}
