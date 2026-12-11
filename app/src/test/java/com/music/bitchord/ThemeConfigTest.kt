package com.music.bitchord

import androidx.compose.ui.graphics.Color
import com.music.bitchord.data.settings.AccentTheme
import com.music.bitchord.data.settings.ThemeMode
import com.music.bitchord.ui.theme.colorSchemeFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeConfigTest {

    @Test
    fun `themeMode includes AMOLED pure black mode`() {
        assertTrue(ThemeMode.entries.contains(ThemeMode.AMOLED))
    }

    @Test
    fun `amoled scheme uses pure black background and surface`() {
        val amoled = colorSchemeFor(darkTheme = true, amoled = true, accent = AccentTheme.DEFAULT)
        val regularDark = colorSchemeFor(darkTheme = true, amoled = false, accent = AccentTheme.DEFAULT)
        assertEquals(Color.Black, amoled.background)
        assertEquals(Color.Black, amoled.surface)
        assertEquals(Color.White, amoled.primary)
        assertTrue(amoled.surfaceVariant.red < regularDark.surfaceVariant.red)
    }

    @Test
    fun `default monochrome accent preserves black and white primary`() {
        val light = colorSchemeFor(darkTheme = false, amoled = false, accent = AccentTheme.DEFAULT)
        val dark = colorSchemeFor(darkTheme = true, amoled = false, accent = AccentTheme.DEFAULT)
        assertEquals(Color.Black, light.primary)
        assertEquals(Color.White, light.onPrimary)
        assertEquals(Color.White, dark.primary)
        assertEquals(Color.Black, dark.onPrimary)
    }

    @Test
    fun `all custom accents override primary and secondary with readable contrast`() {
        val nonDefault = AccentTheme.entries.filter { it != AccentTheme.DEFAULT }
        for (accent in nonDefault) {
            for ((dark, amoled) in listOf(false to false, true to false, true to true)) {
                val scheme = colorSchemeFor(darkTheme = dark, amoled = amoled, accent = accent)
                assertEquals(scheme.primary, scheme.secondary)
                assertEquals(scheme.onPrimary, scheme.onSecondary)
                assertNotEquals(scheme.primary, scheme.onPrimary)
                assertNotEquals(
                    if (dark) Color.White else Color.Black,
                    scheme.primary,
                )
            }
        }
    }
}
