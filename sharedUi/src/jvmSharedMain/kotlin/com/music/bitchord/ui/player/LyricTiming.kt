package com.music.bitchord.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.ui.rememberIsForeground
import kotlin.math.abs

internal fun adjustedLyricsPosition(positionMs: Long, offsetMs: Int): Long =
    (positionMs - offsetMs.toLong()).coerceAtLeast(0L)

internal fun adjustedLyricsSeekTarget(lineTimeMs: Long, offsetMs: Int): Long =
    (lineTimeMs + offsetMs.toLong()).coerceAtLeast(0L)

/**
 * What the lyrics read the playhead through: the player's latest reading,
 * shifted by the lyrics offset, together with when it was taken and whether the
 * player has jumped since — see [LyricClock] for why all three are needed.
 *
 * Read only from the frame loop and from effects, never in composition. Read in
 * composition, every reading recomposed the whole lyric panel twice a second;
 * and a value captured there and a stamp read later in the frame could belong
 * to two different readings, which is the very mismatch this exists to stop.
 */
@Stable
internal class LyricPlayhead(
    private val position: PlaybackPosition,
    private val offsetMs: State<Int>,
) {
    val positionMs: Long get() = adjustedLyricsPosition(position.positionMs, offsetMs.value)

    val sampledAtNanos: Long get() = position.sampledAtNanos

    /**
     * Changes whenever the lyrics are meant to jump: the player seeking, or the
     * reader moving the lyrics offset — which shifts every reading at once, and
     * without saying so would look like a reading gone wrong.
     */
    val discontinuity: Long
        get() = (position.sampledSeeks.toLong() shl 32) or (offsetMs.value.toLong() and 0xFFFF_FFFFL)

    fun reading(isPlaying: Boolean): LyricClockReading {
        val sampledAt = sampledAtNanos
        return LyricClockReading(
            positionMs = positionMs,
            sampledAtMs = if (sampledAt > 0L) nanosToMs(sampledAt) else Double.NaN,
            discontinuity = discontinuity,
            isPlaying = (position.isPlaying ?: isPlaying) && position.advancing,
        )
    }
}

/** The playhead shifted by what the user chose for [songId]. */
@Composable
internal fun rememberLyricPlayhead(position: PlaybackPosition, songId: String): LyricPlayhead {
    val offsets = PlayerSettings.songLyricsOffsets.collectAsStateWithLifecycle()
    val offset = remember(songId) { derivedStateOf { offsets.value[songId] ?: 0 } }
    return remember(position, offset) { LyricPlayhead(position, offset) }
}

private fun nanosToMs(nanos: Long): Double = nanos / 1_000_000.0

/**
 * The song position, ticking every frame.
 *
 * The player reports where it is about twice a second, which is fine for a
 * scrubber and far too coarse for a highlight that has to keep up with a
 * singer. This runs a clock on the frames in between and lets the readings
 * steer it — see [LyricClock] for why steering, rather than setting, is the
 * difference between a sweep that glides and one that stutters or stalls.
 *
 * Returned as state rather than a plain value on purpose: read inside a draw
 * lambda, only the draw phase re-runs each frame. Read in composition, the
 * whole line would recompose sixty times a second.
 */
@Composable
internal fun rememberLyricClock(
    trackKey: Any,
    playhead: LyricPlayhead,
    isPlaying: Boolean,
): MutableLongState {
    val clock = remember(trackKey) {
        mutableLongStateOf(Snapshot.withoutReadObservation { playhead.positionMs })
    }
    val engine = remember(trackKey) { LyricClock(clock.longValue) }

    // Observe transport state with the reading, not the lifetime of a paused composition branch.
    // Includes stopped seeks/offset changes even when the reported position itself is unchanged.
    val foreground = rememberIsForeground()
    LaunchedEffect(engine, playhead, isPlaying, foreground) {
        snapshotFlow { playhead.reading(isPlaying) }.collect { reading ->
            engine.observe(reading, nanosToMs(System.nanoTime()), foreground)?.let {
                clock.longValue = it
            }
        }
    }

    // Gated on the app being on screen. The loop asks for a frame, writes a
    // value that invalidates a drawing, and is handed the next frame for it —
    // which is a request to render continuously for as long as it runs. That is
    // the right trade for a lyric being read and the wrong one for a phone in a
    // pocket, and the composition alone cannot tell the two apart.
    //
    // Every start is a fresh run from the latest reading, so neither a pause
    // nor a spell in the background is mistaken for one very long frame.
    //
    // One loop for the whole run, reading the playhead itself. Keyed on the
    // reading instead, every reading restarted it, and each restart spent a
    // frame waiting for its first frame time — a hitch twice a second.
    LaunchedEffect(engine, playhead, isPlaying, foreground) {
        if (!isPlaying || !foreground) return@LaunchedEffect
        engine.restart()
        while (true) {
            withFrameNanos { frameNanos ->
                // Readings are stamped on the System.nanoTime clock. The frame
                // time is that clock too wherever it is a vsync stamp, and is
                // preferred for being evenly spaced; anywhere it is not, the
                // two are seconds apart and the real clock is used instead.
                val system = System.nanoTime()
                val now = if (abs(system - frameNanos) < SAME_CLOCK_NANOS) frameNanos else system
                clock.longValue = engine.frame(nanosToMs(now), playhead.reading(isPlaying))
            }
        }
    }
    return clock
}

/** A frame time this close to [System.nanoTime] is on the same clock. */
private const val SAME_CLOCK_NANOS = 250_000_000L
