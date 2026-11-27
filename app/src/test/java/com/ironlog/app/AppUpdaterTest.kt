package com.ironlog.app

import com.ironlog.app.util.AppUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {

    @Test
    fun parseVersionCodeFromTag_handlesCommonFormats() {
        assertEquals(2, AppUpdater.parseVersionCodeFromTag("v2"))
        assertEquals(15, AppUpdater.parseVersionCodeFromTag("v15"))
        assertEquals(5, AppUpdater.parseVersionCodeFromTag("v1.0.5+5"))
        assertEquals(12, AppUpdater.parseVersionCodeFromTag("build-12"))
        assertEquals(4, AppUpdater.parseVersionCodeFromTag("v1.0.4"))
        assertNull(AppUpdater.parseVersionCodeFromTag("release"))
    }

    @Test
    fun normalizeAndValidateRepoSlug() {
        assertEquals("teo/ironlog-releases", AppUpdater.normalizeRepoSlug("https://github.com/teo/ironlog-releases.git"))
        assertEquals("teo/ironlog-releases", AppUpdater.normalizeRepoSlug("github.com/teo/ironlog-releases/"))
        assertTrue(AppUpdater.isValidRepoSlug("teo/ironlog-releases"))
        assertFalse(AppUpdater.isValidRepoSlug("invalid repo"))
        assertFalse(AppUpdater.isValidRepoSlug("onlyowner"))
    }
}
