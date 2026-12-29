package com.music.bitchord.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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

    /** How tall the window is, for a pull to be a part of it. */
    internal var height = 1

    /** How much of the window the player covers, 0 to 1. */
    val cover: Float get() = 1f - travel.value

    /** Moves the player by [delta] pixels, downwards where it is above nought. */
    suspend fun dragBy(delta: Float) = travel.snapTo((travel.value + delta / height).coerceIn(0f, 1f))

    /** Where the player goes once the finger is off it: on, if it was thrown or taken far enough, or back. */
    suspend fun letGo(velocity: Float, fling: Float) {
        if (isOpen) {
            if (velocity > fling || travel.value > TURNING_TRAVEL) return close()
        } else {
            if (velocity < -fling || travel.value < 1f - TURNING_TRAVEL) return open()
        }
        travel.animateTo(if (isOpen) 0f else 1f, tween(SLIDE_MS / 2))
    }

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
    Spacer(Modifier.fillMaxSize().onSizeChanged { state.height = it.height.coerceAtLeast(1) })
    if (!state.isVisible) return
    val scope = rememberCoroutineScope()
    val fling = with(LocalDensity.current) { PLAYER_FLING.toPx() }
    Box(
        modifier
            .fillMaxSize()
            .graphicsLayer { translationY = state.travel.value * size.height }
            .draggable(
                rememberDraggableState { delta -> scope.launch { state.dragBy(delta) } },
                Orientation.Vertical,
                onDragStopped = { velocity -> scope.launch { state.letGo(velocity, fling) } },
            ),
    ) { content() }
}

private const val SLIDE_MS = 320
private const val TURNING_TRAVEL = 0.2f
/** How fast a throw has to be to open or close the player by itself, a second. */
val PLAYER_FLING = 700.dp
private val SlideEasing = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
