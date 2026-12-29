package com.music.bitchord

import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeModeTest {

    @Test
    fun `a fresh install follows the phone`() {
        assertEquals(ThemeMode.SYSTEM, AppSettings.themeModeOf(null))
    }

    @Test
    fun `the pure black theme of an earlier version stays dark`() {
        assertEquals(ThemeMode.DARK, AppSettings.themeModeOf("AMOLED"))
    }

    @Test
    fun `a stored choice is kept`() {
        ThemeMode.entries.forEach { assertEquals(it, AppSettings.themeModeOf(it.name)) }
    }
}
