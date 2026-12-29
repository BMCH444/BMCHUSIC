package com.music.bitchord.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp

/** A little cover drawn in shades of [color]: YouTube has none for its moods. [seed] settles which one. */
@Composable
internal fun TileArt(seed: Int, color: Color, modifier: Modifier) {
    val shape = RoundedCornerShape(12.dp)
    Canvas(modifier.shadow(6.dp, shape).clip(shape)) {
        val pale = lerp(color, Color.White, 0.72f)
        val soft = lerp(color, Color.White, 0.4f)
        val deep = lerp(color, Color.Black, 0.55f)
        drawRect(Brush.linearGradient(listOf(pale, soft)))
        when (seed.mod(5)) {
            0 -> sunOverWater(pale, color, deep)
            1 -> rings(deep)
            2 -> peaks(color, deep)
            3 -> bars(deep)
            else -> moon(pale, color, deep)
        }
    }
}

private fun DrawScope.wave(top: Float, color: Color) {
    val w = size.width
    val h = size.height
    drawPath(
        Path().apply {
            moveTo(0f, h * top)
            cubicTo(w * 0.2f, h * (top - 0.14f), w * 0.3f, h * (top - 0.14f), w * 0.5f, h * top)
            cubicTo(w * 0.7f, h * (top + 0.14f), w * 0.8f, h * (top + 0.14f), w, h * top)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        },
        color,
    )
}

private fun DrawScope.sunOverWater(pale: Color, mid: Color, deep: Color) {
    drawCircle(lerp(pale, Color.White, 0.6f), size.width * 0.2f, Offset(size.width * 0.5f, size.height * 0.42f))
    wave(0.62f, mid)
    wave(0.78f, deep)
}

private fun DrawScope.moon(pale: Color, mid: Color, deep: Color) {
    drawRect(Brush.verticalGradient(listOf(deep, mid)))
    drawCircle(lerp(pale, Color.White, 0.5f), size.width * 0.15f, Offset(size.width * 0.68f, size.height * 0.3f))
    wave(0.7f, lerp(mid, deep, 0.6f))
    wave(0.84f, deep)
}

private fun DrawScope.rings(deep: Color) {
    for (ring in 1..5) {
        drawCircle(deep.copy(alpha = 0.75f), size.width * 0.095f * ring, center, style = Stroke(size.width * 0.03f))
    }
}

private fun DrawScope.peaks(mid: Color, deep: Color) {
    val w = size.width
    val h = size.height
    fun peak(x: Float, y: Float, half: Float, color: Color) = drawPath(
        Path().apply {
            moveTo(w * x, h * y)
            lineTo(w * (x + half), h)
            lineTo(w * (x - half), h)
            close()
        },
        color,
    )
    peak(0.7f, 0.36f, 0.5f, mid)
    peak(0.32f, 0.5f, 0.45f, deep)
}

private fun DrawScope.bars(deep: Color) {
    val wide = size.width * 0.08f
    BARS.forEachIndexed { index, tall ->
        val height = size.height * tall
        drawRoundRect(
            deep,
            Offset(size.width * 0.14f + index * wide * 1.6f, (size.height - height) / 2),
            Size(wide, height),
            CornerRadius(wide / 2),
        )
    }
}

private val BARS = listOf(0.22f, 0.5f, 0.34f, 0.66f, 0.44f, 0.24f)
