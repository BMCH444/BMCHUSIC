package com.music.bitchord.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp

/**
 * The seek line: one soft wave from the first second to the last, always read
 * left to right.
 *
 * [fraction] is read while drawing, so the playhead moves without recomposing
 * whatever holds the bar.
 */
@Composable
fun WaveSeekBar(
    fraction: () -> Float,
    onScrub: (Float) -> Unit,
    onScrubEnd: () -> Unit,
    color: Color,
    trackColor: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val currentScrub by rememberUpdatedState(onScrub)
    val currentEnd by rememberUpdatedState(onScrubEnd)
    Box(
        modifier
            .fillMaxWidth()
            .height(52.dp)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(fraction().coerceIn(0f, 1f), 0f..1f)
                if (enabled) {
                    setProgress { target ->
                        currentScrub(target.coerceIn(0f, 1f))
                        currentEnd()
                        true
                    }
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                val inset = DOT_RADIUS.toPx()
                fun at(x: Float) = ((x - inset) / (size.width - inset * 2f)).coerceIn(0f, 1f)
                awaitEachGesture {
                    val down = awaitFirstDown()
                    // A tap seeks when it lifts; a slide follows the finger. A finger
                    // going up or down is the page's own drag and is left to it.
                    val slid = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ ->
                        change.consume()
                        currentScrub(at(change.position.x))
                    }
                    if (slid != null) {
                        horizontalDrag(slid.id) {
                            it.consume()
                            currentScrub(at(it.position.x))
                        }
                        currentEnd()
                    } else {
                        val last = currentEvent.changes.firstOrNull { it.id == down.id }
                        if (last != null && !last.pressed && !last.isConsumed) {
                            currentScrub(at(last.position.x))
                            currentEnd()
                        }
                    }
                }
            }
            .drawWithCache {
                val inset = DOT_RADIUS.toPx()
                val width = size.width - inset * 2f
                val wave = wavePath(Offset(inset, 0f), Size(width, size.height))
                val line = Stroke(4.5.dp.toPx(), cap = StrokeCap.Round)
                onDrawBehind {
                    val at = fraction().coerceIn(0f, 1f)
                    val x = inset + width * at
                    clipRect(left = x) { drawPath(wave, trackColor, style = line) }
                    clipRect(right = x) { drawPath(wave, color, style = line) }
                    drawCircle(color, radius = inset, center = Offset(x, waveY(at) * size.height))
                }
            },
    )
}

private val DOT_RADIUS = 8.dp

/** The wave's cubic pieces, in fractions of its box: end and two controls each. */
private class Piece(val x0: Float, val y0: Float, val x1: Float, val y1: Float, val x2: Float, val y2: Float, val x3: Float, val y3: Float)

private val WAVE = listOf(
    Piece(0f, .69f, .12f, .69f, .17f, .20f, .25f, .20f),
    Piece(.25f, .20f, .34f, .20f, .37f, .80f, .46f, .80f),
    Piece(.46f, .80f, .54f, .80f, .56f, .27f, .64f, .27f),
    Piece(.64f, .27f, .71f, .27f, .79f, .62f, 1f, .54f),
)

private fun wavePath(origin: Offset, box: Size) = Path().apply {
    fun px(x: Float) = origin.x + x * box.width
    fun py(y: Float) = origin.y + y * box.height
    moveTo(px(WAVE.first().x0), py(WAVE.first().y0))
    WAVE.forEach { cubicTo(px(it.x1), py(it.y1), px(it.x2), py(it.y2), px(it.x3), py(it.y3)) }
}

private fun cubic(a: Float, b: Float, c: Float, d: Float, t: Float): Float {
    val u = 1f - t
    return u * u * u * a + 3f * u * u * t * b + 3f * u * t * t * c + t * t * t * d
}

/** The wave's height at [x], both in fractions of its box. The wave never doubles back, so halving finds it. */
internal fun waveY(x: Float): Float {
    val piece = WAVE.firstOrNull { x <= it.x3 } ?: WAVE.last()
    var low = 0f
    var high = 1f
    repeat(18) {
        val middle = (low + high) / 2f
        if (cubic(piece.x0, piece.x1, piece.x2, piece.x3, middle) < x) low = middle else high = middle
    }
    return cubic(piece.y0, piece.y1, piece.y2, piece.y3, low)
}
