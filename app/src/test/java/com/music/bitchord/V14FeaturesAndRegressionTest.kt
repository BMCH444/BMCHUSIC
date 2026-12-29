package com.music.bitchord

import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.LyricsFontSize
import com.music.bitchord.data.settings.LyricsTextAlignment
import com.music.bitchord.playback.PrefetchMode
import com.music.bitchord.playback.resolvePrefetchMode
import com.music.bitchord.ui.player.LYRICS_VIDEO_CLIP_MAX_MS
import com.music.bitchord.ui.player.LyricsVideoAspectRatio
import com.music.bitchord.ui.player.LyricsVideoBackgroundMode
import com.music.bitchord.ui.player.LyricsVideoExportConfig
import com.music.bitchord.ui.player.LyricsVideoFrameRate
import com.music.bitchord.ui.player.LyricsVideoResolution
import com.music.bitchord.ui.player.SOLID_COLOR_PRESETS
import com.music.bitchord.ui.player.clampLyricsVideoSegment
import com.music.bitchord.ui.player.estimateLyricsVideoRequiredBytes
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
 * - [BmchLyricsVideoConfig] 1:1 / 9:16 dimensions, solid presets, and segment clamping
 */
class V14FeaturesAndRegressionTest {

    @Test
    fun `lyrics typography enums expose expected scaling and alignment options`() {
        assertTrue(LyricsFontSize.SMALL.scale < LyricsFontSize.DEFAULT.scale)
        assertEquals(1.0f, LyricsFontSize.DEFAULT.scale, 0.001f)
        assertTrue(LyricsFontSize.LARGE.scale > LyricsFontSize.DEFAULT.scale)
        assertTrue(LyricsFontSize.EXTRA_LARGE.scale > LyricsFontSize.LARGE.scale)
        assertEquals(setOf(LyricsTextAlignment.AUTO, LyricsTextAlignment.CENTER), LyricsTextAlignment.entries.toSet())
    }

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

    // ── BMCH Lyrics Video Pro Config ──────────────────────────────────────────

    @Test
    fun `lyrics video config supports 9 to 16 and 1 to 1 even dimensions and custom backgrounds`() {
        LyricsVideoResolution.entries.forEach { res ->
            val (w9, h9) = LyricsVideoAspectRatio.PORTRAIT_9_16.dimensions(res)
            assertEquals(0, w9 % 2)
            assertEquals(0, h9 % 2)
            assertEquals(w9 * 16, h9 * 9)

            val (w1, h1) = LyricsVideoAspectRatio.SQUARE_1_1.dimensions(res)
            assertEquals(0, w1 % 2)
            assertEquals(w1, h1)
        }

        val squareConfig = LyricsVideoExportConfig(
            resolution = LyricsVideoResolution.FHD_1080,
            aspectRatio = LyricsVideoAspectRatio.SQUARE_1_1,
        )
        assertEquals(1080 to 1080, squareConfig.outputDimensions())

        val portraitBytes = estimateLyricsVideoRequiredBytes(
            LyricsVideoResolution.FHD_1080,
            LyricsVideoFrameRate.FPS_30,
            LYRICS_VIDEO_CLIP_MAX_MS,
            LyricsVideoAspectRatio.PORTRAIT_9_16,
        )
        val squareBytes = estimateLyricsVideoRequiredBytes(
            LyricsVideoResolution.FHD_1080,
            LyricsVideoFrameRate.FPS_30,
            LYRICS_VIDEO_CLIP_MAX_MS,
            LyricsVideoAspectRatio.SQUARE_1_1,
        )
        assertTrue(squareBytes <= portraitBytes)

        assertTrue(SOLID_COLOR_PRESETS.isNotEmpty())
        assertTrue(0xFF000000.toInt() in SOLID_COLOR_PRESETS)
        assertEquals(
            setOf(
                LyricsVideoBackgroundMode.ANIMATED_COVER,
                LyricsVideoBackgroundMode.GALLERY_IMAGE,
                LyricsVideoBackgroundMode.GALLERY_VIDEO,
                LyricsVideoBackgroundMode.SOLID_COLOR,
            ),
            LyricsVideoBackgroundMode.entries.toSet(),
        )

        val shortClamp = clampLyricsVideoSegment(requestedStartMs = 1_000L, trackDurationMs = 500L)
        assertEquals(0L, shortClamp.startMs)
        assertEquals(1_000L, shortClamp.endMs)
    }
}
