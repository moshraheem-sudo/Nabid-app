package com.nabd.app

import com.nabd.app.data.AppUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {

    @Test
    fun normalizeVersion_stripsPrefixAndSuffix() {
        assertEquals("2.6.0", AppUpdater.normalizeVersion("v2.6.0"))
        assertEquals("2.10.1", AppUpdater.normalizeVersion("V2.10.1-beta"))
        assertEquals("3.0", AppUpdater.normalizeVersion("release 3.0"))
        assertEquals("", AppUpdater.normalizeVersion("latest"))
    }

    @Test
    fun isVersionNewer_comparesSemanticNumbersProperly() {
        assertTrue(AppUpdater.isVersionNewer("v2.6.0", "2.5.0"))
        assertTrue(AppUpdater.isVersionNewer("2.10.0", "2.9.9"))
        assertTrue(AppUpdater.isVersionNewer("3.0", "2.9.5"))
        assertTrue(AppUpdater.isVersionNewer("2.5.1", "2.5"))

        assertFalse(AppUpdater.isVersionNewer("2.5.0", "2.5.0"))
        assertFalse(AppUpdater.isVersionNewer("v2.5", "2.5.0"))
        assertFalse(AppUpdater.isVersionNewer("2.4.9", "2.5.0"))
        assertFalse(AppUpdater.isVersionNewer("invalid", "2.5.0"))
    }

    @Test
    fun formatBytesMb_formatsCleanly() {
        assertEquals("0.0", AppUpdater.formatBytesMb(0L))
        assertEquals("1.0", AppUpdater.formatBytesMb(1024L * 1024L))
        assertEquals("14.5", AppUpdater.formatBytesMb((14.5 * 1024.0 * 1024.0).toLong()))
    }
}
