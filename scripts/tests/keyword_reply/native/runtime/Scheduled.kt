package com.aeonlab.toolkit.hooks.items.scheduledtask
data class ScheduledTaskContentItem(
    val type: Int,
    val value: String,
    val method: String = "GET",
    val postBody: String = "",
    val jsonPath: String = "",
    val backupUrls: List<String> = emptyList()
)

object ScheduledTaskSettings {
        const val TYPE_TEXT = 0
        const val TYPE_IMAGE = 1
        const val TYPE_VIDEO = 2
        const val TYPE_FILE = 3
        const val TYPE_EMOJI = 4
        const val TYPE_VOICE = 5
        const val TYPE_XML = 6
        const val TYPE_FAVORITE = 7
        const val TYPE_SELECTED_MESSAGE = 8
        const val TYPE_NET_TEXT = 9
        const val TYPE_NET_IMAGE = 10
        const val TYPE_NET_VIDEO = 11
        const val TYPE_NET_VOICE = 12
        const val TYPE_NET_EMOJI = 13
}
