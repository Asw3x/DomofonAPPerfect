package com.example.domonapperfect

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateManagerTest {

    @Test
    fun isNewerVersion_detectsMinorAndMajorBumps() {
        assertTrue(UpdateManager.isNewerVersion("1.1", "1.2"))
        assertTrue(UpdateManager.isNewerVersion("1.1", "2.0"))
        assertTrue(UpdateManager.isNewerVersion("1.9", "1.10"))
        assertTrue(UpdateManager.isNewerVersion("v1.0.0", "v1.0.1"))
    }

    @Test
    fun isNewerVersion_returnsFalseForEqualOrOlderVersions() {
        assertFalse(UpdateManager.isNewerVersion("1.1", "1.1"))
        assertFalse(UpdateManager.isNewerVersion("1.2", "1.1"))
        assertFalse(UpdateManager.isNewerVersion("2.0", "1.99"))
        assertFalse(UpdateManager.isNewerVersion("1.1.0", "1.1"))
    }

    @Test
    fun isNewerVersion_handlesEmptyOrInvalidInputsSafely() {
        assertFalse(UpdateManager.isNewerVersion("", "1.1"))
        assertFalse(UpdateManager.isNewerVersion("1.1", ""))
    }
}
