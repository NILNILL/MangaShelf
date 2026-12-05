package com.mangashelf.reader.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun comparesVersionsNumerically() {
        assertTrue(UpdateChecker.compareVersions("1.3.1", "1.3.0") > 0)
        assertTrue(UpdateChecker.compareVersions("1.10.0", "1.9.9") > 0)
        assertTrue(UpdateChecker.compareVersions("2.0", "1.9.9") > 0)
        assertEquals(0, UpdateChecker.compareVersions("1.3.0", "1.3.0"))
        assertTrue(UpdateChecker.compareVersions("1.2.9", "1.3.0") < 0)
    }

    @Test
    fun ignoresVPrefixAndMissingParts() {
        assertEquals(0, UpdateChecker.compareVersions("v1.3", "1.3.0"))
    }
}
