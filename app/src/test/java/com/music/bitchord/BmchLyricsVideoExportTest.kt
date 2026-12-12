package com.music.bitchord

import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.ui.player.LYRICS_VIDEO_CLIP_MAX_MS
import com.music.bitchord.ui.player.LyricsVideoFrameRate
import com.music.bitchord.ui.player.LyricsVideoResolution
import com.music.bitchord.ui.player.clampLyricsVideoSegment
import com.music.bitchord.ui.player.cubicBezierLyricEase
import com.music.bitchord.ui.player.estimateLyricsVideoRequiredBytes
import com.music.bitchord.ui.player.hasArabicScript
import com.music.bitchord.ui.player.suggestedLyricsVideoStartMs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests 9:16 BMCH Lyrics Video Export configuration, segment clamping, storage
 * estimation, Arabic script detection, and PlayerLyrics cubic-bezier curve parity.
 */
class BmchLyricsVideoExportTest {

    @Test
    fun `resolutions enforce exact vertical 9 to 16 even dimensions`() {
        LyricsVideoResolution.entries.forEach { res ->
            assertEquals("${res.label} width must be even", 0, res.width % 2)
            assertEquals("${res.label} height must be even", 0, res.height % 2)
            assertEquals("${res.label} must be 9:16", res.width * 16, res.height * 9)
        }
    }

    @Test
    fun `segment clamping caps at 30s and handles short or edge-bounded tracks`() {
        val mid = clampLyricsVideoSegment(requestedStartMs = 45_000L, trackDurationMs = 210_000L)
        assertEquals(45_000L, mid.startMs)
        assertEquals(75_000L, mid.endMs)
        assertEquals(LYRICS_VIDEO_CLIP_MAX_MS, mid.durationMs)

        val tail = clampLyricsVideoSegment(requestedStartMs = 200_000L, trackDurationMs = 210_000L)
        assertEquals(180_000L, tail.startMs)
        assertEquals(210_000L, tail.endMs)
        assertEquals(LYRICS_VIDEO_CLIP_MAX_MS, tail.durationMs)

        val shortTrack = clampLyricsVideoSegment(requestedStartMs = 15_000L, trackDurationMs = 18_500L)
        assertEquals(0L, shortTrack.startMs)
        assertEquals(18_500L, shortTrack.endMs)
        assertEquals(18_500L, shortTrack.durationMs)

        val emptyDuration = clampLyricsVideoSegment(requestedStartMs = -500L, trackDurationMs = 0L)
        assertEquals(0L, emptyDuration.startMs)
        assertEquals(LYRICS_VIDEO_CLIP_MAX_MS, emptyDuration.endMs)
    }

    @Test
    fun `suggested start prefers active lyric near playhead or first synced line`() {
        val lines = listOf(
            LyricLine(timeMs = 12_000L, text = "How can you see into my eyes"),
            LyricLine(timeMs = 38_000L, text = "Like open doors"),
            LyricLine(timeMs = 70_000L, text = "Leading you down into my core"),
        )
        val atChorus = suggestedLyricsVideoStartMs(lines, currentPositionMs = 41_000L, trackDurationMs = 220_000L)
        assertEquals(37_400L, atChorus)

        val atIntro = suggestedLyricsVideoStartMs(lines, currentPositionMs = 0L, trackDurationMs = 220_000L)
        assertEquals(11_500L, atIntro)
    }

    @Test
    fun `required storage estimate scales properly across resolution, fps, and duration`() {
        val hd30 = estimateLyricsVideoRequiredBytes(LyricsVideoResolution.HD_720, LyricsVideoFrameRate.FPS_30, 30_000L)
        val fhd30 = estimateLyricsVideoRequiredBytes(LyricsVideoResolution.FHD_1080, LyricsVideoFrameRate.FPS_30, 30_000L)
        val fhd60 = estimateLyricsVideoRequiredBytes(LyricsVideoResolution.FHD_1080, LyricsVideoFrameRate.FPS_60, 30_000L)
        assertTrue(hd30 > 0L)
        assertTrue(fhd30 > hd30)
        assertTrue(fhd60 > fhd30)
    }

    @Test
    fun `arabic script detection identifies Arabic accurately`() {
        assertTrue(hasArabicScript("كأبواب مفتوحة"))
        assertTrue(hasArabicScript("Mixed مع عربي"))
        assertFalse(hasArabicScript("Bring Me To Life"))
        assertFalse(hasArabicScript(""))
    }

    @Test
    fun `lyric easing curve is monotonic across unit interval`() {
        assertEquals(0f, cubicBezierLyricEase(-0.2f), 1e-4f)
        assertEquals(1f, cubicBezierLyricEase(1.2f), 1e-4f)
        var prev = cubicBezierLyricEase(0f)
        for (step in 1..20) {
            val cur = cubicBezierLyricEase(step / 20f)
            assertTrue("Curve decreased at step $step: $prev -> $cur", cur >= prev)
            prev = cur
        }
    }
}
