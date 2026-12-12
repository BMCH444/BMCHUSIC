package com.music.bitchord

import androidx.media3.common.C
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.AudioEffectPreset
import com.music.bitchord.data.settings.BitPerfectMode
import com.music.bitchord.data.settings.LyricsFontSize
import com.music.bitchord.data.settings.LyricsTextAlignment
import com.music.bitchord.playback.AbLoop
import com.music.bitchord.playback.PrefetchMode
import com.music.bitchord.playback.audio.AudioBlock
import com.music.bitchord.playback.audio.ReverbAudioProcessor
import com.music.bitchord.playback.audio.dspNeedsLimiter
import com.music.bitchord.playback.resolvePrefetchMode
import com.music.bitchord.playback.wakeModeForOutput
import com.music.bitchord.ui.player.AbLoopUi
import com.music.bitchord.ui.player.LYRICS_VIDEO_CLIP_MAX_MS
import com.music.bitchord.ui.player.LyricsVideoAspectRatio
import com.music.bitchord.ui.player.LyricsVideoBackgroundMode
import com.music.bitchord.ui.player.LyricsVideoExportConfig
import com.music.bitchord.ui.player.LyricsVideoFrameRate
import com.music.bitchord.ui.player.LyricsVideoResolution
import com.music.bitchord.ui.player.SOLID_COLOR_PRESETS
import com.music.bitchord.ui.player.clampLyricsVideoSegment
import com.music.bitchord.ui.player.estimateLyricsVideoRequiredBytes
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.nio.file.Files
import kotlin.math.abs

/**
 * Automated regression suite covering BMCHUSIC v1.4.0 features and bug fixes:
 * - Stereo Freeverb [ReverbAudioProcessor] & [dspNeedsLimiter]
 * - [AbLoop] section looping & track-change cleanup
 * - [AppSettings] Eco & Battery Saver effective resolution and [AudioEffectPreset] matching
 * - [wakeModeForOutput] exclusive DAC wake-lock gating
 * - [resolvePrefetchMode] Eco & metered prefetch throttling
 * - [CrashReporter] local log storage, sorting, pruning, and path-traversal protection
 * - [BmchLyricsVideoConfig] 1:1 / 9:16 dimensions, solid presets, and segment clamping
 */
class V14FeaturesAndRegressionTest {

    @Before
    fun setUp() {
        AbLoop.clear()
    }

    @After
    fun tearDown() {
        AbLoop.clear()
    }

    // ── Stereo Reverb DSP & Limiter ───────────────────────────────────────────

    @Test
    fun `reverb at zero leaves stereo audio block untouched and inactive`() {
        val reverb = ReverbAudioProcessor().apply {
            configure(sampleRate = 44_100, channelCount = 2)
            amount = 0f
        }
        assertFalse(reverb.isActive)

        val frames = 256
        val block = AudioBlock(channelCount = 2, capacityFrames = frames)
        val expected = FloatArray(frames * 2) { idx ->
            ((idx % 19) - 9) * 0.05f
        }
        expected.copyInto(block.samples)
        block.setFrameCount(frames)

        reverb.process(block)

        assertArrayEquals(expected, block.samples, 0f)
        assertFalse(reverb.isActive)
    }

    @Test
    fun `reverb produces finite stereo wet tail after excitation and clears on reset`() {
        val reverb = ReverbAudioProcessor().apply {
            configure(sampleRate = 44_100, channelCount = 2)
            amount = 0.65f
        }
        assertTrue(reverb.isActive)

        val chunkFrames = 512
        val block = AudioBlock(channelCount = 2, capacityFrames = chunkFrames)

        // Feed 2,048 active frames (~46 ms) so the 15 ms mix glide opens and comb lines charge.
        repeat(4) { chunk ->
            for (f in 0 until chunkFrames) {
                val sample = if (chunk == 0 && f < 64) 0.5f else 0.1f
                block.samples[f * 2] = sample
                block.samples[f * 2 + 1] = sample
            }
            block.setFrameCount(chunkFrames)
            reverb.process(block)
        }

        // Feed 4,096 silent frames and verify a finite, non-zero, stereo-spread wet tail rings out.
        var maxTailL = 0f
        var maxTailR = 0f
        var maxStereoDiff = 0f
        repeat(8) {
            block.samples.fill(0f)
            block.setFrameCount(chunkFrames)
            reverb.process(block)
            for (f in 0 until chunkFrames) {
                val l = block.samples[f * 2]
                val r = block.samples[f * 2 + 1]
                assertFalse("Left sample became NaN", l.isNaN())
                assertFalse("Right sample became NaN", r.isNaN())
                assertTrue("Left sample overflowed: $l", abs(l) < 5f)
                assertTrue("Right sample overflowed: $r", abs(r) < 5f)
                maxTailL = maxOf(maxTailL, abs(l))
                maxTailR = maxOf(maxTailR, abs(r))
                maxStereoDiff = maxOf(maxStereoDiff, abs(l - r))
            }
        }

        assertTrue("Expected audible left reverb tail, got $maxTailL", maxTailL > 1e-3f)
        assertTrue("Expected audible right reverb tail, got $maxTailR", maxTailR > 1e-3f)
        assertTrue("Expected stereo spread between L/R reverb tails, got $maxStereoDiff", maxStereoDiff > 1e-4f)

        reverb.amount = 0f
        reverb.reset()
        assertFalse(reverb.isActive)
    }

    @Test
    fun `dspNeedsLimiter enables soft limiter when reverb is active and keeps 4-arg compat`() {
        assertFalse(
            dspNeedsLimiter(
                equalizerShaping = false,
                spatialEnabled = false,
                transitionFiltering = false,
                echoEngaged = false,
            ),
        )
        assertFalse(
            dspNeedsLimiter(
                equalizerShaping = false,
                spatialEnabled = false,
                transitionFiltering = false,
                echoEngaged = false,
                reverbEnabled = false,
            ),
        )
        assertTrue(
            dspNeedsLimiter(
                equalizerShaping = false,
                spatialEnabled = false,
                transitionFiltering = false,
                echoEngaged = false,
                reverbEnabled = true,
            ),
        )
        assertTrue(
            dspNeedsLimiter(
                equalizerShaping = true,
                spatialEnabled = false,
                transitionFiltering = false,
                echoEngaged = false,
            ),
        )
    }

    // ── A–B Section Loop ──────────────────────────────────────────────────────

    @Test
    fun `AbLoop manages A and B boundaries, swaps reversed points, wraps at B, and resets on track change`() {
        AbLoop.setPointA("trackA", 20_000L)
        assertEquals("trackA", AbLoop.state.value.trackId)
        assertEquals(20_000L, AbLoop.state.value.startMs)
        assertNull(AbLoop.state.value.endMs)
        assertFalse(AbLoop.state.value.enabled)

        // Setting B too close to A enforces MIN_SPAN_MS.
        AbLoop.setPointB("trackA", 20_100L)
        assertTrue(AbLoop.state.value.enabled)
        assertEquals(20_000L + AbLoop.MIN_SPAN_MS, AbLoop.state.value.endMs)

        // Setting B earlier than A automatically swaps them so A < B always holds.
        AbLoop.setPointA("trackA", 45_000L)
        AbLoop.setPointB("trackA", 12_000L)
        val loop = AbLoop.state.value
        assertEquals(12_000L, loop.startMs)
        assertEquals(45_000L, loop.endMs)
        assertTrue(loop.isComplete)
        assertTrue(loop.enabled)

        assertNull(AbLoop.shouldWrapPosition("trackA", 11_000L, loop))
        assertNull(AbLoop.shouldWrapPosition("trackA", 44_999L, loop))
        assertEquals(12_000L, AbLoop.shouldWrapPosition("trackA", 45_000L, loop))
        assertEquals(12_000L, AbLoop.shouldWrapPosition("trackA", 46_250L, loop))
        assertNull(AbLoop.shouldWrapPosition("otherTrack", 46_250L, loop))
        assertNull(AbLoop.shouldWrapPosition("trackA", 46_250L, loop.copy(enabled = false)))

        // Same track keeps loop; switching track clears it.
        AbLoop.onTrackChanged("trackA")
        assertTrue(AbLoop.state.value.enabled)

        AbLoop.onTrackChanged("trackB")
        assertEquals(AbLoopUi(), AbLoop.state.value)
    }

    // ── Eco Mode & Audio Effect Presets ───────────────────────────────────────

    @Test
    fun `computeEffectiveEco activates on manual Eco or when following active system battery saver`() {
        assertFalse(AppSettings.computeEffectiveEco(manualEco = false, followSystem = false, systemPowerSave = false))
        assertFalse(AppSettings.computeEffectiveEco(manualEco = false, followSystem = false, systemPowerSave = true))
        assertFalse(AppSettings.computeEffectiveEco(manualEco = false, followSystem = true, systemPowerSave = false))
        assertTrue(AppSettings.computeEffectiveEco(manualEco = false, followSystem = true, systemPowerSave = true))
        assertTrue(AppSettings.computeEffectiveEco(manualEco = true, followSystem = false, systemPowerSave = false))
        assertTrue(AppSettings.computeEffectiveEco(manualEco = true, followSystem = true, systemPowerSave = false))
        assertTrue(AppSettings.computeEffectiveEco(manualEco = true, followSystem = false, systemPowerSave = true))
        assertTrue(AppSettings.computeEffectiveEco(manualEco = true, followSystem = true, systemPowerSave = true))
    }

    @Test
    fun `matchingAudioEffectPreset resolves all presets and returns null for custom settings`() {
        AudioEffectPreset.entries.forEach { preset ->
            assertEquals(
                preset,
                AppSettings.matchingAudioEffectPreset(preset.speed, preset.pitch, preset.reverb),
            )
        }
        assertEquals(
            AudioEffectPreset.SLOWED_REVERB,
            AppSettings.matchingAudioEffectPreset(0.825f, 0.905f, 0.455f),
        )
        assertNull(AppSettings.matchingAudioEffectPreset(1.10f, 0.95f, 0.30f))
    }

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
    fun `wakeModeForOutput holds wake lock only for owned exclusive DAC playback`() {
        assertEquals(C.WAKE_MODE_LOCAL, wakeModeForOutput(ownsSession = true, BitPerfectMode.USB_DIRECT))
        assertEquals(C.WAKE_MODE_LOCAL, wakeModeForOutput(ownsSession = true, BitPerfectMode.DAP_EXCLUSIVE))
        assertEquals(C.WAKE_MODE_NONE, wakeModeForOutput(ownsSession = true, BitPerfectMode.OFF))
        assertEquals(C.WAKE_MODE_NONE, wakeModeForOutput(ownsSession = true, BitPerfectMode.USB_ANDROID))
        assertEquals(C.WAKE_MODE_NONE, wakeModeForOutput(ownsSession = false, BitPerfectMode.USB_DIRECT))
        assertEquals(C.WAKE_MODE_NONE, wakeModeForOutput(ownsSession = false, BitPerfectMode.DAP_EXCLUSIVE))
    }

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
