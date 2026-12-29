package com.music.bitchord.ui.components

import java.text.Bidi
import kotlin.test.Test
import kotlin.test.assertEquals

class DottedTest {
    /** The words of [line] from right to left, as a right-to-left page shows them. */
    private fun fromTheRight(line: String): List<String> {
        val words = Regex("\\S+").findAll(line).toList()
        val bidi = Bidi(line, Bidi.DIRECTION_RIGHT_TO_LEFT)
        val levels = ByteArray(words.size) { bidi.getLevelAt(words[it].range.first { at -> line[at] != '\u200F' }).toByte() }
        val shown = words.map { it.value.trim('\u200F') }.toTypedArray<Any>()
        Bidi.reorderVisually(levels, 0, shown, 0, shown.size)
        return shown.map { it.toString() }.reversed()
    }

    @Test
    fun `a count keeps its number when a Latin name comes before it`() {
        val parts = listOf("Dinos", "65 ألف")
        assertEquals(listOf("Dinos", "•", "65", "ألف"), fromTheRight(dotted(parts, rtl = true)))
        // What the marks are for.
        assertEquals(listOf("65", "•", "Dinos", "ألف"), fromTheRight(parts.joinToString(" • ")))
    }

    @Test
    fun `a single part is left as it is`() = assertEquals("Album", dotted(listOf("Album"), rtl = false))
}
