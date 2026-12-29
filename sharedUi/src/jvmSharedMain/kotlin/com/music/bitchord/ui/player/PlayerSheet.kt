package com.music.bitchord.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Whether the full player is up, and how far it has slid. */
@Stable
class PlayerSheetState(initiallyOpen: Boolean = false) {
    var isOpen by mutableStateOf(initiallyOpen)
        private set

    /** 0 with the player filling the screen, 1 with it out of sight. */
    internal val travel = Animatable(if (initiallyOpen) 0f else 1f)

    /** On screen at all, moving or still. */
    val isVisible by derivedStateOf { isOpen || travel.value < 1f }

    /** Covers the page completely, so the page need not be drawn. */
    val coversPage by derivedStateOf { isOpen && travel.value == 0f }

    fun open() {
        isOpen = true
    }

    fun close() {
        isOpen = false
    }

    companion object {
        val Saver: Saver<PlayerSheetState, Boolean> = Saver({ it.isOpen }, { PlayerSheetState(it) })
    }
}

@Composable
fun rememberPlayerSheetState(): PlayerSheetState = rememberSaveable(saver = PlayerSheetState.Saver) { PlayerSheetState() }

/** Slides [content] over the whole window and back down, by [state] or by a pull of the finger. */
@Composable
fun PlayerSheet(
    state: PlayerSheetState,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    LaunchedEffect(state.isOpen, reduceMotion) {
        val target = if (state.isOpen) 0f else 1f
        if (reduceMotion) state.travel.snapTo(target) else state.travel.animateTo(target, tween(SLIDE_MS, easing = SlideEasing))
    }
    if (!state.isVisible) return
    val scope = rememberCoroutineScope()
    val height = remember { intArrayOf(1) }
    val fling = with(LocalDensity.current) { CLOSING_FLING.toPx() }
    Box(
        modifier
            .fillMaxSize()
            .onSizeChanged { height[0] = it.height.coerceAtLeast(1) }
            .graphicsLayer { translationY = state.travel.value * size.height }
            .draggable(
                rememberDraggableState { delta ->
                    scope.launch { state.travel.snapTo((state.travel.value + delta / height[0]).coerceIn(0f, 1f)) }
                },
                Orientation.Vertical,
                onDragStopped = { velocity ->
                    if (state.travel.value > CLOSING_TRAVEL || velocity > fling) {
                        state.close()
                    } else {
                        scope.launch { state.travel.animateTo(0f, tween(SLIDE_MS / 2)) }
                    }
                },
            ),
    ) { content() }
}

private const val SLIDE_MS = 320
private const val CLOSING_TRAVEL = 0.2f
private val CLOSING_FLING = 700.dp
private val SlideEasing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
