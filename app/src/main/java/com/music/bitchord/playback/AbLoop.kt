package com.music.bitchord.playback

import com.music.bitchord.ui.player.AbLoopUi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages the active song's A–B loop section boundaries.
 * Pure position-wrapping logic is extracted into [shouldWrapPosition] for unit testing.
 */
object AbLoop {
    internal const val MIN_SPAN_MS = 500L
    private const val DEFAULT_LOOKBACK_MS = 5_000L

    private val _state = MutableStateFlow(AbLoopUi())
    val state: StateFlow<AbLoopUi> = _state.asStateFlow()

    fun setPointA(trackId: String, positionMs: Long) {
        val safePos = positionMs.coerceAtLeast(0L)
        val current = _state.value
        val existingEnd = current.endMs?.takeIf {
            current.trackId == trackId && it >= safePos + MIN_SPAN_MS
        }
        _state.value = AbLoopUi(
            trackId = trackId,
            startMs = safePos,
            endMs = existingEnd,
            enabled = existingEnd != null,
        )
    }

    fun setPointB(trackId: String, positionMs: Long) {
        val safePos = positionMs.coerceAtLeast(0L)
        val current = _state.value
        val rawA = if (current.trackId == trackId && current.startMs != null) {
            current.startMs
        } else {
            (safePos - DEFAULT_LOOKBACK_MS).coerceAtLeast(0L)
        }
        val (a, b) = if (safePos < rawA) safePos to rawA else rawA to safePos
        val finalB = maxOf(b, a + MIN_SPAN_MS)
        _state.value = AbLoopUi(
            trackId = trackId,
            startMs = a,
            endMs = finalB,
            enabled = true,
        )
    }

    fun clear() {
        _state.value = AbLoopUi()
    }

    fun onTrackChanged(trackId: String?) {
        val currentTrack = _state.value.trackId ?: return
        if (currentTrack != trackId) {
            clear()
        }
    }

    internal fun shouldWrapPosition(
        trackId: String?,
        positionMs: Long,
        loop: AbLoopUi,
    ): Long? {
        if (!loop.enabled || trackId == null || loop.trackId != trackId) return null
        val start = loop.startMs ?: return null
        val end = loop.endMs ?: return null
        if (end - start < MIN_SPAN_MS) return null
        return if (positionMs >= end) start else null
    }
}
