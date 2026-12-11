package com.music.bitchord.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaWidgetSizingTest {

    @Test
    fun `compact two-cell width uses stacked layout`() {
        val size = MediaWidget.computeWidgetSize(
            widthDp = 110,
            heightDp = 110,
            density = 3f,
            wideBandPx = 180,
            compactBandPx = 198,
            cornerRadiusPx = 48f,
        )
        assertFalse(size.wide)
        assertEquals(330, size.widthPx)
        assertEquals(330, size.heightPx)
        assertEquals(198, size.bandPx)
    }

    @Test
    fun `compact five-column four-cell launcher triggers wide layout`() {
        for (dp in listOf(196, 200, 210)) {
            val size = MediaWidget.computeWidgetSize(
                widthDp = dp,
                heightDp = 110,
                density = 3f,
                wideBandPx = 180,
                compactBandPx = 198,
                cornerRadiusPx = 48f,
            )
            assertTrue("Expected wide layout for ${dp}dp", size.wide)
            assertEquals(180, size.bandPx)
        }
    }

    @Test
    fun `five-column resize fits inside memory and edge caps cleanly`() {
        val size = MediaWidget.computeWidgetSize(
            widthDp = 320,
            heightDp = 180,
            density = 3f,
            wideBandPx = 180,
            compactBandPx = 198,
            cornerRadiusPx = 48f,
        )
        assertTrue(size.wide)
        assertTrue(size.widthPx <= 1200)
        assertTrue(size.heightPx <= 1200)
        assertTrue(size.widthPx * size.heightPx <= 900_000)
    }

    @Test
    fun `tall vertical resize scales band proportionally and caps pixel area`() {
        val size = MediaWidget.computeWidgetSize(
            widthDp = 400,
            heightDp = 400,
            density = 3f,
            wideBandPx = 180,
            compactBandPx = 198,
            cornerRadiusPx = 48f,
        )
        assertTrue(size.wide)
        assertTrue(size.widthPx * size.heightPx <= 905_000)
        // 1200x1200 raw scaled by sqrt(900000 / 1440000) = ~0.7906 -> band ~142px
        assertTrue(size.bandPx in 135..150)
    }
}
