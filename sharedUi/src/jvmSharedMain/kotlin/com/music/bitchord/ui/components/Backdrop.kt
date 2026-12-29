package com.music.bitchord.ui.components

import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toIntSize
import com.music.bitchord.ui.theme.glass

/** The page as the bars floating over it see it, for them to show through frosted glass. */
@Stable
class Backdrop internal constructor(internal val layer: GraphicsLayer) {
    internal var origin by mutableStateOf(Offset.Zero)

    /** Told to the bars when the page is drawn again, which would otherwise keep showing its last picture. */
    internal var drawn by mutableIntStateOf(0)
    internal var count = 0
}

/** Null where the phone cannot blur, or [enabled] says not to spend the work: the bars are solid then. */
@Composable
fun rememberBackdrop(enabled: Boolean): Backdrop? {
    val layer = rememberGraphicsLayer()
    val backdrop = remember(layer) { Backdrop(layer) }
    return backdrop.takeIf { enabled && canBlur }
}

/** Draws this page, and keeps what was drawn for the bars over it. */
fun Modifier.behindGlass(backdrop: Backdrop?): Modifier = if (backdrop == null) this else this
    .onGloballyPositioned { backdrop.origin = it.positionInWindow() }
    .drawWithContent {
        backdrop.layer.record { this@drawWithContent.drawContent() }
        drawLayer(backdrop.layer)
        backdrop.drawn = ++backdrop.count
    }

/** A floating bar of frosted glass over [backdrop]. */
fun Modifier.frosted(backdrop: Backdrop?, shape: Shape): Modifier = composed {
    val glass = MaterialTheme.glass
    val shaped = clip(shape)
    val filled = if (backdrop == null) {
        shaped.drawBehind { drawRect(glass.solidBar) }
    } else {
        val blurred = rememberGraphicsLayer()
        var at by remember { mutableStateOf(Offset.Zero) }
        shaped
            .onGloballyPositioned { at = it.positionInWindow() }
            .drawBehind {
                backdrop.drawn
                val shift = backdrop.origin - at
                val radius = BLUR.toPx()
                blurred.renderEffect = BlurEffect(radius, radius, TileMode.Clamp)
                blurred.record(size = size.toIntSize()) {
                    translate(shift.x, shift.y) { drawLayer(backdrop.layer) }
                }
                drawLayer(blurred)
                drawRect(glass.bar)
            }
    }
    filled.border(1.dp, glass.edgeBrush, shape)
}

private val BLUR = 22.dp
