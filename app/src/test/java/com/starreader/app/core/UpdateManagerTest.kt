package com.starreader.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateManagerTest {
    @Test
    fun parseVersionCodeFromReleaseNotes() {
        assertEquals(9, UpdateManager.parseVersionCode("versionCode=9\n\nStar Reader 2.4.0"))
        assertEquals(12, UpdateManager.parseVersionCode("  versionCode = 12  "))
        assertNull(UpdateManager.parseVersionCode("no code here"))
    }

    @Test
    fun compareSemanticVersions() {
        assertTrue(UpdateManager.isNewerVersion("v2.4.0", "2.3.4"))
        assertTrue(UpdateManager.isNewerVersion("2.10.0", "2.9.9"))
        assertFalse(UpdateManager.isNewerVersion("2.3.4", "2.3.4"))
        assertFalse(UpdateManager.isNewerVersion("2.3.3", "2.3.4"))
    }
}
