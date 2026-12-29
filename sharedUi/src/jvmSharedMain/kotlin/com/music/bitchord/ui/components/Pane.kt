package com.music.bitchord.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.theme.glass

/** Where a row stands in the pane of glass it shares with the rows around it. */
@Immutable
data class PanePart(val first: Boolean, val last: Boolean) {
    companion object {
        fun of(index: Int, count: Int) = PanePart(index == 0, index == count - 1)
    }
}

/** How far a shared pane stands from the sides of the page. */
val PANE_MARGIN = 14.dp

/** The margin inside a shared pane, on either side of its rows. */
val PANE_GUTTER = 12.dp

private val PANE_CORNER = 26.dp

/**
 * One slice of a pane that runs behind several rows of a lazy list. Each row
 * draws its own slice, so the pane is as long as the list and is never laid out whole.
 */
@Composable
fun Modifier.paneSlice(part: PanePart, margin: Dp = PANE_MARGIN): Modifier {
    val glass = MaterialTheme.glass
    val top = if (part.first) PANE_CORNER else 0.dp
    val bottom = if (part.last) PANE_CORNER else 0.dp
    return padding(horizontal = margin)
        .clip(if (part.first || part.last) RoundedCornerShape(top, top, bottom, bottom) else RectangleShape)
        .drawWithCache {
            val corner = CornerRadius(PANE_CORNER.toPx())
            val line = 1.dp.toPx()
            // The slice of an outline that carries on past whichever ends are not the pane's own.
            val beyond = corner.y * 2
            val y = if (part.first) line / 2 else -beyond
            val height = size.height - y + if (part.last) -line / 2 else beyond
            val outline = Size(size.width - line, height)
            val lit = glass.topEdgeBrush(size.height * 0.8f)
            onDrawBehind {
                drawRect(glass.pane)
                drawRoundRect(if (part.first) lit else glass.rimBrush, Offset(line / 2, y), outline, corner, style = Stroke(line))
                if (!part.first) {
                    val inset = PANE_GUTTER.toPx()
                    drawLine(glass.line, Offset(inset, 0f), Offset(size.width - inset, 0f), line)
                }
            }
        }
}
