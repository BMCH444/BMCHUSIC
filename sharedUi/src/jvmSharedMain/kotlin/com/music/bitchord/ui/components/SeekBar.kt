package com.music.bitchord.ui.components

import androidx.compose.ui.draw.drawBehind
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
 * The seek line, always read left to right.
 *
 * [fraction] is read while drawing, so the playhead moves without recomposing
 * whatever holds the bar.
 */
@Composable
fun SeekBar(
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
            .height(40.dp)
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
            .drawBehind {
                val inset = DOT_RADIUS.toPx()
                val width = size.width - inset * 2f
                val y = size.height / 2f
                val x = inset + width * fraction().coerceIn(0f, 1f)
                val thick = 5.dp.toPx()
                drawLine(trackColor, Offset(inset, y), Offset(inset + width, y), thick, StrokeCap.Round)
                drawLine(color, Offset(inset, y), Offset(x, y), thick, StrokeCap.Round)
                drawCircle(color, inset, Offset(x, y))
            },
    )
}

private val DOT_RADIUS = 7.dp
