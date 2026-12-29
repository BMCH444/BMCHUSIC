package com.music.bitchord

import com.music.bitchord.data.settings.AppSettings.audioQualityOf
import com.music.bitchord.data.settings.AudioQuality
import org.junit.Assert.assertEquals
import org.junit.Test

/** The four old steps became two; a stored choice has to land on the nearer one. */
class AudioQualitySettingTest {
    @Test
    fun `the data-saving choices stay data-saving`() {
        assertEquals(AudioQuality.LOW, audioQualityOf("LOW"))
    }

    @Test
    fun `everything else is the best YouTube has`() {
        listOf("HIGH", "LOSSLESS", "nonsense", "", null).forEach { stored ->
            assertEquals("$stored", AudioQuality.HIGH, audioQualityOf(stored))
        }
    }
}
