package com.aeonlab.toolkit.hooks.items.linkparse

internal enum class LinkParseAction { AUTO, VIDEO, AUDIO }

internal data class LinkParseMediaRules(
    val video: Boolean = true,
    val audio: Boolean = false,
    val gallery: Boolean = true,
    val manualVideo: Boolean = false,
    val manualAudio: Boolean = false
) {
    fun anyAutomatic() = video || audio || gallery

    fun permitsManual(action: LinkParseAction): Boolean = when (action) {
        LinkParseAction.AUTO -> false
        LinkParseAction.VIDEO -> manualVideo
        LinkParseAction.AUDIO -> manualAudio
    }

    fun sendVideo(action: LinkParseAction): Boolean = when (action) {
        LinkParseAction.AUTO -> video
        LinkParseAction.VIDEO -> manualVideo
        LinkParseAction.AUDIO -> false
    }

    fun sendAudio(action: LinkParseAction): Boolean = when (action) {
        LinkParseAction.AUTO -> audio
        LinkParseAction.VIDEO -> false
        LinkParseAction.AUDIO -> manualAudio
    }

    fun sendGallery(action: LinkParseAction) =
        action == LinkParseAction.AUTO && gallery
}
