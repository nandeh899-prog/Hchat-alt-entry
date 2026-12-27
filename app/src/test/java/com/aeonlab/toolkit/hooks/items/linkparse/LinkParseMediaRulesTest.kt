package com.aeonlab.toolkit.hooks.items.linkparse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkParseMediaRulesTest {
    @Test fun `defaults keep 1177 behavior`() {
        val r = LinkParseMediaRules()
        assertTrue(r.anyAutomatic())
        assertTrue(r.sendVideo(LinkParseAction.AUTO))
        assertFalse(r.sendAudio(LinkParseAction.AUTO))
        assertTrue(r.sendGallery(LinkParseAction.AUTO))
        assertFalse(r.permitsManual(LinkParseAction.VIDEO))
        assertFalse(r.permitsManual(LinkParseAction.AUDIO))
    }
    @Test fun `audio only mode skips video`() {
        val r = LinkParseMediaRules(video = false, audio = true, gallery = false)
        assertTrue(r.anyAutomatic())
        assertFalse(r.sendVideo(LinkParseAction.AUTO))
        assertTrue(r.sendAudio(LinkParseAction.AUTO))
        assertFalse(r.sendGallery(LinkParseAction.AUTO))
    }
    @Test fun `both enabled send independently`() {
        val r = LinkParseMediaRules(audio = true)
        assertTrue(r.sendVideo(LinkParseAction.AUTO))
        assertTrue(r.sendAudio(LinkParseAction.AUTO))
    }
    @Test fun `manual actions independent of automatic`() {
        val r = LinkParseMediaRules(video = false, gallery = false, manualVideo = true, manualAudio = true)
        assertFalse(r.anyAutomatic())
        assertTrue(r.permitsManual(LinkParseAction.VIDEO))
        assertTrue(r.permitsManual(LinkParseAction.AUDIO))
        assertTrue(r.sendVideo(LinkParseAction.VIDEO))
        assertTrue(r.sendAudio(LinkParseAction.AUDIO))
        assertFalse(r.sendVideo(LinkParseAction.AUTO))
        assertFalse(r.sendAudio(LinkParseAction.AUTO))
        assertFalse(r.sendGallery(LinkParseAction.VIDEO))
        assertFalse(r.sendGallery(LinkParseAction.AUDIO))
    }
    @Test fun `manual off blocks manual action`() {
        val r = LinkParseMediaRules(manualAudio = true)
        assertTrue(r.permitsManual(LinkParseAction.AUDIO))
        assertFalse(r.permitsManual(LinkParseAction.VIDEO))
    }
    @Test fun `independent switches cover all combinations`() {
        for (mask in 0 until 32) {
            fun bit(n: Int) = (mask and (1 shl n)) != 0
            val r = LinkParseMediaRules(bit(0), bit(1), bit(2), bit(3), bit(4))
            assertEquals(bit(0) || bit(1) || bit(2), r.anyAutomatic())
            for (a in LinkParseAction.entries) {
                val auto = a == LinkParseAction.AUTO
                val video = a == LinkParseAction.VIDEO
                val audio = a == LinkParseAction.AUDIO
                assertEquals((auto && bit(0)) || (video && bit(3)), r.sendVideo(a))
                assertEquals((auto && bit(1)) || (audio && bit(4)), r.sendAudio(a))
                assertEquals(auto && bit(2), r.sendGallery(a))
                assertEquals((video && bit(3)) || (audio && bit(4)), r.permitsManual(a))
            }
        }
    }
}
