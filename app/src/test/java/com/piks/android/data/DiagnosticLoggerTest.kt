package com.piks.android.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticLoggerTest {

    @Test
    fun ringBufferDropsOldestEntriesAndReturnsNewestFirst() {
        val logger = DiagnosticLogger(maxEntries = 3)
        logger.log("Auth", "step 1")
        logger.log("Media", "step 2")
        logger.log("Vault", "step 3")
        logger.log("Download", "step 4")

        val snap = logger.snapshot()
        assertEquals(3, snap.size)
        assertEquals("step 4", snap[0].message)
        assertEquals("step 3", snap[1].message)
        assertEquals("step 2", snap[2].message)
    }

    @Test
    fun exportAndClearWorkCleanly() {
        val logger = DiagnosticLogger(maxEntries = 10)
        logger.log("Backup", "started scan")
        val exported = logger.exportText()
        assertTrue(exported.contains("[Backup] started scan"))

        logger.clear()
        assertTrue(logger.snapshot().isEmpty())
    }
}
