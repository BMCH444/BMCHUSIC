package com.music.bitchord

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.music.bitchord.ui.components.coverColorsOf
import com.music.bitchord.ui.components.toLight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverLightTest {
    private val side = 12

    private fun cover(color: (x: Int, y: Int) -> Color) = coverColorsOf(IntArray(side * side) { color(it % side, it / side).toArgb() }, side)

    private fun contrast(a: Color, b: Color): Float {
        val (dark, pale) = listOf(a.luminance(), b.luminance()).sorted()
        return (pale + 0.05f) / (dark + 0.05f)
    }

    @Test
    fun `each quarter keeps its own colour`() {
        val corners = listOf(Color.Red, Color.Green, Color.Blue, Color.Yellow)
        val found = cover { x, y -> if (y < 6) corners[if (x < 6) 0 else 1] else corners[if (x < 6) 3 else 2] }
        assertEquals(corners, found.drop(1))
    }

    @Test
    fun `white words read on any cover by night, and dark ones by day`() {
        val covers = listOf(Color.White, Color.Black, Color.Red, Color.Green, Color.Blue, Color.Yellow, Color.Cyan, Color.Magenta, Color.Gray)
        for (color in covers) {
            val found = cover { _, _ -> color }
            val night = found.toLight(night = true)
            val day = found.toLight(night = false)
            for (light in night.lights + night.page) assertTrue("$color by night", contrast(Color.White, light) >= 4.5f)
            for (light in day.lights + day.page) assertTrue("$color by day", contrast(Color(0xFF15304A), light) >= 4.5f)
        }
    }
}
