package com.onebitmonochrome.blacksbbox.view.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShortcutTargetTest {
    @Test
    fun missingOrMalformedTargetCannotLaunchAnything() {
        for (pkg in listOf(null, "", "../other", "org.test/Activity")) {
            assertNull(shortcutTarget(pkg, 0) { _, _ -> error("Unexpected lookup") })
        }
    }

    @Test
    fun missingSpaceOrTestSpaceNeverUsesTheDailySpace() {
        for (space in listOf(-1, 1)) {
            assertNull(shortcutTarget("org.example.sample", space) { _, _ -> error("Unexpected lookup") })
        }
    }

    @Test
    fun removedAppDoesNotFallBackToAnotherCopy() {
        assertNull(shortcutTarget("org.example.sample", 0) { _, space -> space == 1 })
    }

    @Test
    fun onlyReturnsAnInstalledPackageInUserZero() {
        val target = shortcutTarget("org.example.sample", 0) { pkg, space ->
            pkg == "org.example.sample" && space == 0
        }
        assertEquals("org.example.sample", target)
    }
}
