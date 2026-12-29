package com.music.bitchord.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp

/** What a page is painted with: one deep colour, and the soft lights shining in it. */
@Immutable
data class PageLight(val page: Color, val lights: List<Color>)

/** What the panes are made of. They need no blur of their own: the light behind them is soft already. */
@Immutable
class GlassColors(
    val light: PageLight,
    private val fillTop: Color,
    private val fill: Color,
    private val edge: Color,
    private val edgeQuiet: Color,
    /** Between the rows of one pane. */
    val line: Color,
    /** Tints a bar that floats over moving content. */
    val bar: Color,
    /** The one button that matters most on a page, and what is on it. */
    val button: Color,
    val onButton: Color,
) {
    /** Lit from the top corner, as the edge is. */
    val paneBrush = Brush.linearGradient(0f to fillTop, 0.5f to fill, 1f to fill)
    val edgeBrush = Brush.linearGradient(0f to edge, 0.4f to edgeQuiet, 0.7f to edgeQuiet, 1f to edge)
    val pane: Color get() = fill
    val rimBrush = SolidColor(edgeQuiet)

    /** The edge of the first slice of a longer pane: down to the quiet edge of the next slice by [height]. */
    fun topEdgeBrush(height: Float) = Brush.verticalGradient(0f to edge, 1f to edgeQuiet, endY = height)

    /** A bar where nothing can be blurred behind it. */
    val solidBar: Color = bar.copy(alpha = 0.94f).compositeOver(light.page).copy(alpha = 0.96f)
}

private val NightGlass = GlassColors(
    light = PageLight(Ice.Night, listOf(Color(0xFF2F86A6), Color(0xFF3D4F9C), Color(0xFF1D6D7C), Color(0xFF27538A), Color(0xFF1F5F86))),
    fillTop = Color(0x38D6F0FC),
    fill = Color(0x1CBEE2F5),
    edge = Color(0x59E1F4FF),
    edgeQuiet = Color(0x17E1F4FF),
    line = Color(0x17E1F4FF),
    bar = Color(0x99204460),
    button = Color(0xFFEAF6FC),
    onButton = Color(0xFF10283D),
)

private val DayGlass = GlassColors(
    light = PageLight(Ice.Day, listOf(Color(0xFF8FD3E6), Color(0xFFB9C8F2), Color(0xFF9FDCD9), Color(0xFFA9C9EC), Color(0xFFFFFFFF))),
    fillTop = Color(0xA6FFFFFF),
    fill = Color(0x70FFFFFF),
    edge = Color(0xF2FFFFFF),
    edgeQuiet = Color(0x66FFFFFF),
    line = Color(0x1F15304A),
    bar = Color(0xB3F0F9FE),
    button = Color(0xFF1C4A68),
    onButton = Color.White,
)

val MaterialTheme.glass: GlassColors
    @Composable @ReadOnlyComposable
    get() = if (colorScheme.isNight) NightGlass else DayGlass

/** A pane of glass: a pale fill and an edge that catches the light. */
@Composable
fun Modifier.glass(shape: Shape = MaterialTheme.shapes.large): Modifier {
    val glass = MaterialTheme.glass
    return clip(shape).background(glass.paneBrush).border(1.dp, glass.edgeBrush, shape)
}

/** Paints a page with [light]. Its lights are read while drawing, so they can be moved without recomposing. */
fun Modifier.pageLight(light: () -> PageLight): Modifier = drawWithCache {
    val now = light()
    val width = size.width
    val height = size.height
    val glows = now.lights.zip(PLACES).map { (color, place) ->
        val centre = Offset(place.x * width, place.y * height)
        // As wide as a phone at least, and never so wide on a tablet that the lights run together.
        val radius = maxOf(width, height * 0.42f) * place.reach
        Brush.radialGradient(
            0f to color.copy(alpha = 0.85f),
            0.3f to color.copy(alpha = 0.66f),
            0.55f to color.copy(alpha = 0.34f),
            0.8f to color.copy(alpha = 0.09f),
            1f to color.copy(alpha = 0f),
            center = centre,
            radius = radius,
        )
    }
    onDrawBehind {
        drawRect(now.page)
        glows.forEach { drawRect(it) }
    }
}

@Composable
fun Modifier.pageLight(): Modifier {
    val light = MaterialTheme.glass.light
    return pageLight { light }
}

private class Place(val x: Float, val y: Float, val reach: Float)

/** Where each light stands: the four corners in turn, then a quiet one in the middle. */
private val PLACES = listOf(
    Place(0.36f, 0.05f, 0.72f),
    Place(1.02f, 0.18f, 0.68f),
    Place(1.05f, 0.66f, 0.66f),
    Place(0.02f, 0.84f, 0.74f),
    Place(0.5f, 0.42f, 0.6f),
)
