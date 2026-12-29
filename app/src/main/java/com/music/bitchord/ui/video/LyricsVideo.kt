package com.music.bitchord.ui.video

import com.music.bitchord.data.lyrics.LyricLine

/** The longest clip that gets made. */
const val CLIP_MAX_MS = 30_000L

/** Frames a second in the finished video. */
const val CLIP_FPS = 30

enum class ClipShape(val label: String, val width: Int, val height: Int) {
    STORY("9:16", 1080, 1920),
    SQUARE("1:1", 1080, 1080),
}

/** How a clip looks. [photo] is a picture off the phone to put behind the words, or null for the cover. */
data class ClipLook(
    val shape: ClipShape = ClipShape.STORY,
    val photo: String? = null,
    val translated: Boolean = false,
    val signed: Boolean = true,
)

/** The stretch of a song from [startMs] that a clip shows. */
data class Clip(val startMs: Long, val lengthMs: Long) {
    val endMs: Long get() = startMs + lengthMs
}

/** The clip nearest to starting at [startMs] that a song of [durationMs] has room for. */
fun clipAt(startMs: Long, durationMs: Long): Clip {
    val length = durationMs.coerceIn(1L, CLIP_MAX_MS)
    return Clip(startMs.coerceIn(0L, (durationMs - length).coerceAtLeast(0L)), length)
}

/** Where to start a clip when the song is at [positionMs]: a breath before the line being sung. */
fun suggestedStart(lines: List<LyricLine>, positionMs: Long): Long {
    val timed = lines.filter { !it.isGap && it.timeMs > 0 }
    val line = timed.lastOrNull { it.timeMs <= positionMs } ?: timed.firstOrNull()
    return ((line?.timeMs ?: positionMs) - LEAD_IN_MS).coerceAtLeast(0L)
}

/** When each of [lines] is sung. Words with no times are spread evenly over the song. */
fun lineStarts(lines: List<LyricLine>, durationMs: Long): LongArray =
    if (lines.any { it.timeMs > 0 }) {
        LongArray(lines.size) { lines[it].timeMs }
    } else {
        LongArray(lines.size) { it * durationMs / lines.size }
    }

/**
 * Which line the eye is on at [positionMs], counted in lines: 2.0 is the third
 * one, 2.5 is halfway to the next, -1.0 is before the first is sung.
 */
fun focusAt(starts: LongArray, positionMs: Long): Float {
    val now = positionMs + GLIDE_LEAD_MS
    val line = starts.indexOfLast { it <= now }
    if (line < 0) return -1f
    // Quick lines get a quicker move, so it is over before the next begins.
    val room = if (line < starts.lastIndex) minOf(GLIDE_MS, starts[line + 1] - starts[line]) else GLIDE_MS
    val along = ((now - starts[line]) / room.toFloat()).coerceIn(0f, 1f)
    return line - 1 + along * along * (3f - 2f * along)
}

fun hasArabic(text: String): Boolean = text.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.ARABIC }

private const val LEAD_IN_MS = 500L

/** How long the words take to move up a line, and how long before it is sung they start to. */
private const val GLIDE_MS = 400L
private const val GLIDE_LEAD_MS = 200L
