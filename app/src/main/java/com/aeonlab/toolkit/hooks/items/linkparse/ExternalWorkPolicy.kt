package com.aeonlab.toolkit.hooks.items.linkparse

import java.net.URI

internal object ExternalWorkPolicy {
    private val short = Regex("/[A-Za-z0-9_-]{3,96}/?")
    private val video = Regex("/video/(?:BV[A-Za-z0-9]{10}|av[0-9]{1,18})/?")
    private val ks = Regex("/(?:short-video|photo|fw/photo)/[A-Za-z0-9_-]{4,96}/?")
    private val tik = Regex("/(?:@[A-Za-z0-9._-]+/video/[0-9]{10,24}|t/[A-Za-z0-9_-]{4,80})/?")
    private val feed = Regex("(?:^|&)id=([A-Za-z0-9_-]{4,100})(?:&|$)")
    fun matches(host: String, path: String, query: String?): Boolean = when (host) {
        "v.kuaishou.com", "v.chenzhongtech.com", "b23.tv", "vm.tiktok.com", "vt.tiktok.com",
        "v.ixigua.com", "h5.pipix.com", "share.huoshan.com" -> short.matches(path)
        "www.kuaishou.com", "kuaishou.com", "m.kuaishou.com" -> ks.matches(path)
        "bilibili.com", "m.bilibili.com", "www.bilibili.com" -> video.matches(path)
        "www.tiktok.com", "tiktok.com" -> tik.matches(path)
        "www.ixigua.com", "ixigua.com" -> path.matches(Regex("/[0-9]{10,24}/?"))
        "h5.weishi.qq.com" -> path == "/weishi/feed/" && feed.containsMatchIn(query.orEmpty())
        else -> false
    }

    // Strip tracking parameters and never forward the surrounding message.
    fun shareUrl(match: WorkLinkMatcher.Match): String? {
        val uri = URI(match.url)
        val host = uri.host?.lowercase() ?: return null
        val path = uri.rawPath ?: return null
        val base = "https://$host$path"
        if (host != "h5.weishi.qq.com") return base
        val id = feed.find(uri.rawQuery.orEmpty())?.groupValues?.get(1) ?: return null
        return "$base?id=$id"
    }

    private val cdns = listOf("kwaicdn.com", "kwai.net", "gifshow.com", "ksapisrv.com",
        "bilivideo.com", "bilivideo.cn", "tiktokcdn.com", "tiktokcdn-us.com", "tiktokv.com",
        "douyinvod.com", "ixiguavideo.com", "pstatp.com", "weishi.qq.com", "video.qq.com",
        "tc.qq.com", "bytecdn.cn", "pipix.com", "huoshan.com")
    fun mediaHost(host: String) = cdns.any { host == it || host.endsWith(".$it") }
}
