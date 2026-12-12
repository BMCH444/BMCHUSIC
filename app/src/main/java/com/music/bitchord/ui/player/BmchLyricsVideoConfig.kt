package com.music.bitchord.ui.player

import com.music.bitchord.data.lyrics.LyricLine
import kotlin.math.abs

/** Maximum length of one exported BMCH Lyrics Video clip. */
const val LYRICS_VIDEO_CLIP_MAX_MS = 30_000L

/** Minimum exported clip duration for ultra-short or unsynced passages. */
const val LYRICS_VIDEO_CLIP_MIN_MS = 3_000L

/** Extra storage headroom required in cache before starting an encode. */
const val LYRICS_VIDEO_STORAGE_HEADROOM_BYTES = 50L * 1024L * 1024L

/** Vertical 9:16 resolution presets supported by [BmchLyricsVideoExporter]. */
enum class LyricsVideoResolution(
    val width: Int,
    val height: Int,
    val label: String,
    val bitrateBps30Fps: Int,
) {
    HD_720(width = 720, height = 1280, label = "720p", bitrateBps30Fps = 5_500_000),
    FHD_1080(width = 1080, height = 1920, label = "1080p", bitrateBps30Fps = 10_000_000),
}

/** Frame rate presets for exported lyrics videos. */
enum class LyricsVideoFrameRate(val fps: Int) {
    FPS_30(30),
    FPS_60(60),
}

/** Closed `[startMs, endMs]` slice of the song to render and mux into the video. */
data class LyricsVideoSegment(
    val startMs: Long,
    val endMs: Long,
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}

/**
 * Clamps a 30-second (or shorter if the song is under 30s) segment inside `[0, effectiveDurationMs]`.
 */
fun clampLyricsVideoSegment(
    requestedStartMs: Long,
    trackDurationMs: Long,
    targetLengthMs: Long = LYRICS_VIDEO_CLIP_MAX_MS,
): LyricsVideoSegment {
    val safeTarget = targetLengthMs.coerceAtLeast(LYRICS_VIDEO_CLIP_MIN_MS)
    val safeTotal = trackDurationMs.coerceAtLeast(0L)
    if (safeTotal <= 0L) {
        return LyricsVideoSegment(startMs = 0L, endMs = safeTarget)
    }
    if (safeTotal <= safeTarget) {
        return LyricsVideoSegment(startMs = 0L, endMs = safeTotal.coerceAtLeast(1_000L))
    }
    val maxStart = (safeTotal - safeTarget).coerceAtLeast(0L)
    val start = requestedStartMs.coerceIn(0L, maxStart)
    return LyricsVideoSegment(startMs = start, endMs = (start + safeTarget).coerceAtMost(safeTotal))
}

/**
 * Picks an intelligent initial clip start based on the current playhead and lyric timestamps.
 */
fun suggestedLyricsVideoStartMs(
    lines: List<LyricLine>,
    currentPositionMs: Long,
    trackDurationMs: Long,
    targetLengthMs: Long = LYRICS_VIDEO_CLIP_MAX_MS,
): Long {
    val safeTotal = trackDurationMs.coerceAtLeast(0L)
    if (safeTotal <= targetLengthMs && safeTotal > 0L) return 0L
    val synced = lines.filter { !it.isGap && it.timeMs > 0L }
    val rawStart = when {
        currentPositionMs > 0L && synced.isNotEmpty() -> {
            val active = synced.lastOrNull { it.timeMs <= currentPositionMs } ?: synced.first()
            (active.timeMs - 600L).coerceAtLeast(0L)
        }
        currentPositionMs > 0L -> currentPositionMs.coerceAtLeast(0L)
        synced.isNotEmpty() -> (synced.first().timeMs - 500L).coerceAtLeast(0L)
        else -> 0L
    }
    return clampLyricsVideoSegment(rawStart, safeTotal, targetLengthMs).startMs
}

/**
 * Conservative byte estimate for pre-flight free-space checks before starting Media3 Transformer.
 */
fun estimateLyricsVideoRequiredBytes(
    resolution: LyricsVideoResolution,
    frameRate: LyricsVideoFrameRate,
    durationMs: Long,
): Long {
    val clampedMs = durationMs.coerceAtLeast(1_000L)
    val fpsMultiplier = if (frameRate == LyricsVideoFrameRate.FPS_60) 1.35 else 1.0
    val videoBps = resolution.bitrateBps30Fps * fpsMultiplier
    val audioBps = 192_000.0
    val rawBytes = ((videoBps + audioBps) / 8.0) * (clampedMs / 1000.0)
    return (rawBytes * 1.15).toLong().coerceAtLeast(256_000L)
}

/** Detects Arabic/Persian/Urdu codepoints so Canvas typography switches to Vazirmatn and RTL alignment. */
fun hasArabicScript(text: String): Boolean = text.any { ch ->
    val code = ch.code
    code in 0x0600..0x06FF || code in 0x0750..0x077F ||
        code in 0x08A0..0x08FF || code in 0xFB50..0xFDFF ||
        code in 0xFE70..0xFEFF
}

/**
 * Exact solver for `PlayerLyrics.kt`'s `LYRIC_EASING = CubicBezierEasing(0.41f, 0f, 0.12f, 0.99f)`.
 */
fun cubicBezierLyricEase(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    if (x <= 0f || x >= 1f) return x
    val x1 = 0.41f
    val y1 = 0f
    val x2 = 0.12f
    val y2 = 0.99f

    var lo = 0f
    var hi = 1f
    var u = x
    for (i in 0 until 14) {
        u = (lo + hi) * 0.5f
        val oneMinusU = 1f - u
        val bx = 3f * oneMinusU * oneMinusU * u * x1 +
            3f * oneMinusU * u * u * x2 +
            u * u * u
        if (abs(bx - x) < 1e-4f) break
        if (bx < x) lo = u else hi = u
    }
    val oneMinusU = 1f - u
    return (
        3f * oneMinusU * oneMinusU * u * y1 +
            3f * oneMinusU * u * u * y2 +
            u * u * u
        ).coerceIn(0f, 1f)
}
