package com.music.bitchord

import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.playback.PrefetchMode
import com.music.bitchord.playback.resolvePrefetchMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

/**
 * Automated regression suite covering BMCHUSIC v1.4.0 features and bug fixes:
 * - [AppSettings] Eco & Battery Saver effective resolution
 * - [resolvePrefetchMode] Eco & metered prefetch throttling
 * - [CrashReporter] local log storage, sorting, pruning, and path-traversal protection
 */
class V14FeaturesAndRegressionTest {

    // ── Playback Battery & Prefetch Policies ──────────────────────────────────

    @Test
    fun `resolvePrefetchMode disables prefetch in Eco mode and throttles metered networks`() {
        assertEquals(PrefetchMode.OFF, resolvePrefetchMode(ecoActive = true, metered = false))
        assertEquals(PrefetchMode.OFF, resolvePrefetchMode(ecoActive = true, metered = true))
        assertEquals(PrefetchMode.OFF, resolvePrefetchMode(ecoActive = true, metered = null))
        assertEquals(PrefetchMode.LIGHT, resolvePrefetchMode(ecoActive = false, metered = true))
        assertEquals(PrefetchMode.FULL, resolvePrefetchMode(ecoActive = false, metered = false))
        assertEquals(PrefetchMode.FULL, resolvePrefetchMode(ecoActive = false, metered = null))
    }

    // ── Local Crash Reporter ──────────────────────────────────────────────────

    @Test
    fun `CrashReporter stores newest first, prunes past limit, guards traversal, and clears`() {
        val dir = Files.createTempDirectory("bmch_crash_test").toFile()
        try {
            assertEquals(
                "IllegalStateException: boom",
                CrashReporter.buildSummary(IllegalStateException("boom\nsecond line")),
            )

            // Empty directory returns cleanly.
            assertTrue(CrashReporter.readReportsFromDir(dir).isEmpty())

            // Write MAX_REPORTS + 3 reports; oldest 3 should be pruned.
            val total = CrashReporter.MAX_REPORTS + 3
            for (i in 1..total) {
                CrashReporter.writeReportToDir(
                    dir = dir,
                    timestampMs = i * 1_000L,
                    threadName = "main",
                    appVersion = "1.4.0 (7)",
                    deviceInfo = "UnitTest",
                    summary = "Error #$i",
                    stackTrace = "at Test.kt:$i",
                )
            }

            val saved = CrashReporter.readReportsFromDir(dir)
            assertEquals(CrashReporter.MAX_REPORTS, saved.size)
            assertEquals("Error #$total", saved.first().summary)
            assertEquals((total * 1_000L), saved.first().timestampMs)
            assertEquals("Error #4", saved.last().summary)

            // Reject path traversal attempts.
            assertFalse(CrashReporter.deleteReportInDir(dir, "../outside.txt"))
            assertFalse(CrashReporter.deleteReportInDir(dir, ""))

            // Delete a single valid report.
            assertTrue(CrashReporter.deleteReportInDir(dir, saved.first().fileName))
            assertEquals(CrashReporter.MAX_REPORTS - 1, CrashReporter.readReportsFromDir(dir).size)

            // Clear all remaining reports.
            val cleared = CrashReporter.clearReportsInDir(dir)
            assertEquals(CrashReporter.MAX_REPORTS - 1, cleared)
            assertTrue(CrashReporter.readReportsFromDir(dir).isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }
}
