package com.hmy0901.igstorycutter.updater

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {

    @Test
    fun `compareSemVer handles v prefix and patch increments`() {
        assertTrue(AppUpdater.compareSemVer("v1.0.1", "1.0.0") > 0)
        assertTrue(AppUpdater.compareSemVer("v1.1.0", "1.0.9") > 0)
        assertTrue(AppUpdater.compareSemVer("2.0.0", "v1.9.9") > 0)
        assertEquals(0, AppUpdater.compareSemVer("v1.0.0", "1.0.0"))
        assertTrue(AppUpdater.compareSemVer("1.0.0", "v1.0.1") < 0)
    }
}
