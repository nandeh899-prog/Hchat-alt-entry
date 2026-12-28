package com.aeonlab.toolkit.hooks.items.linkparse

import org.junit.Assert.*
import org.junit.Test

class ExternalWorkPolicyTest {
    @Test fun matchesPublicVideoLinks() {
        listOf("v.kuaishou.com/AbC123", "www.kuaishou.com/short-video/abc123",
            "b23.tv/ab12cd", "www.bilibili.com/video/BV1234567890/",
            "vm.tiktok.com/abcd/", "www.tiktok.com/@user/video/1234567890123",
            "www.ixigua.com/1234567890123/", "h5.weishi.qq.com/weishi/feed/?id=1234",
            "h5.pipix.com/ab12/", "share.huoshan.com/test123/").forEach {
            assertEquals(it, WorkLinkMatcher.Platform.EXTERNAL, WorkLinkMatcher.find("https://$it")?.platform)
        }
    }

    @Test fun respectsDisabledPlatforms() {
        val text = "https://b23.tv/abc123 https://v.douyin.com/abc123/"
        assertEquals(WorkLinkMatcher.Platform.DOUYIN,
            WorkLinkMatcher.find(text) { it != WorkLinkMatcher.Platform.EXTERNAL }?.platform)
        assertNull(WorkLinkMatcher.find(text) { false })
    }

    @Test fun sharesOnlyWorkAddress() {
        val m = WorkLinkMatcher.find("正文 https://b23.tv/abc123?tracking=xyz 其他内容")!!
        assertEquals("https://b23.tv/abc123", ExternalWorkPolicy.shareUrl(m))
        val w = WorkLinkMatcher.find("https://h5.weishi.qq.com/weishi/feed/?id=ab12&tracking=xyz")!!
        assertEquals("https://h5.weishi.qq.com/weishi/feed/?id=ab12", ExternalWorkPolicy.shareUrl(w))
    }

    @Test fun rejectsUnrelatedAddresses() {
        listOf("https://b23.tv.example.org/abcd", "https://www.bilibili.com/",
            "https://v.kuaishou.com:8888/abcd", "https://www.tiktok.com/@profile",
            "https://h5.weishi.qq.com/weishi/feed/?other=abcd").forEach {
            assertNull(it, WorkLinkMatcher.find(it))
        }
        assertTrue(ExternalWorkPolicy.mediaHost("v1.kwaicdn.com"))
        assertFalse(ExternalWorkPolicy.mediaHost("kwaicdn.com.example.org"))
        assertFalse(ExternalWorkPolicy.mediaHost("localhost"))
    }
}
