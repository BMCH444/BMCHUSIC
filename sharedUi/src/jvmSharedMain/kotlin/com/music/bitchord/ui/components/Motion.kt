package com.music.bitchord.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.size
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.pause
import com.music.bitchord.sharedui.resources.play
import com.music.bitchord.ui.icons.AppIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** True where nothing should move that does not have to: the battery saver is on. */
val LocalStill = staticCompositionLocalOf { false }

/** Gives a little under the finger, and springs back. */
fun Modifier.springy(to: Float = 0.95f): Modifier = composed {
    if (LocalStill.current) return@composed this
    val scale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    this
        .graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        }
        .pointerInput(to) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                val press = scope.launch {
                    // A finger that lands to scroll is gone from here before this is over.
                    delay(50)
                    scale.animateTo(to, tween(90))
                }
                val up = waitForUpOrCancellation()
                scope.launch {
                    if (up == null) press.cancel() else press.join()
                    scale.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow))
                }
            }
        }
}

/** Play and pause, one turning into the other. */
@Composable
internal fun PlayPauseIcon(isPlaying: Boolean, size: Dp) {
    val still = LocalStill.current
    AnimatedContent(
        targetState = isPlaying,
        transitionSpec = {
            if (still) EnterTransition.None togetherWith ExitTransition.None
            else (scaleIn(spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), 0.4f) + fadeIn(tween(120))) togetherWith
                (scaleOut(tween(120), 0.4f) + fadeOut(tween(90)))
        },
        label = "playPause",
    ) { playing ->
        Icon(
            if (playing) AppIcons.Pause else AppIcons.Play,
            stringResource(if (playing) Res.string.pause else Res.string.play),
            Modifier.size(size),
        )
    }
}
