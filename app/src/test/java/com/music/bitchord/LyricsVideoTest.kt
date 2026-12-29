package com.music.bitchord

import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.ui.video.CLIP_MAX_MS
import com.music.bitchord.ui.video.Clip
import com.music.bitchord.ui.video.ClipShape
import com.music.bitchord.ui.video.clipAt
import com.music.bitchord.ui.video.focusAt
import com.music.bitchord.ui.video.hasArabic
import com.music.bitchord.ui.video.lineStarts
import com.music.bitchord.ui.video.suggestedStart
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsVideoTest {

    private val song = listOf(
        LyricLine(timeMs = 12_000, text = "How can you see into my eyes"),
        LyricLine(timeMs = 38_000, text = "Like open doors"),
        LyricLine(timeMs = 70_000, text = "Leading you down into my core"),
    )

    @Test
    fun `encoders get even sizes in the shape asked for`() {
        ClipShape.entries.forEach { assertTrue(it.label, it.width % 2 == 0 && it.height % 2 == 0) }
        assertEquals(ClipShape.STORY.width * 16, ClipShape.STORY.height * 9)
        assertEquals(ClipShape.SQUARE.width, ClipShape.SQUARE.height)
    }

    @Test
    fun `a clip is half a minute, inside the song`() {
        assertEquals(Clip(45_000, CLIP_MAX_MS), clipAt(45_000, durationMs = 210_000))
        assertEquals(Clip(180_000, CLIP_MAX_MS), clipAt(200_000, durationMs = 210_000))
        assertEquals(Clip(0, CLIP_MAX_MS), clipAt(-500, durationMs = 210_000))
    }

    @Test
    fun `a song shorter than a clip is taken whole`() {
        assertEquals(Clip(0, 18_500), clipAt(15_000, durationMs = 18_500))
    }

    @Test
    fun `the clip starts just before the line being sung, or the first one`() {
        assertEquals(37_500, suggestedStart(song, positionMs = 41_000))
        assertEquals(11_500, suggestedStart(song, positionMs = 0))
        assertEquals(59_500, suggestedStart(listOf(LyricLine(0, "no times")), positionMs = 60_000))
    }

    @Test
    fun `words without times are spread over the song`() {
        val plain = List(4) { LyricLine(0, "line $it") }
        assertArrayEquals(longArrayOf(0, 10_000, 20_000, 30_000), lineStarts(plain, durationMs = 40_000))
        assertArrayEquals(longArrayOf(12_000, 38_000, 70_000), lineStarts(song, durationMs = 200_000))
    }

    @Test
    fun `the eye rests on a line until the next is due`() {
        val starts = longArrayOf(1_000, 5_000, 9_000)
        assertEquals(-1f, focusAt(starts, 0), 0.001f)
        assertEquals(0f, focusAt(starts, 3_000), 0.001f)
        assertEquals(1f, focusAt(starts, 6_000), 0.001f)
        assertEquals(2f, focusAt(starts, 60_000), 0.001f)
    }

    @Test
    fun `it never jumps or turns back, however quick the lines`() {
        val starts = longArrayOf(1_000, 1_100, 1_250, 4_000, 4_000, 4_600)
        var last = focusAt(starts, 0)
        for (ms in 0L..6_000L step 4) {
            val now = focusAt(starts, ms)
            assertTrue("back from $last to $now at $ms", now >= last)
            // The two lines sung together are the one place it may step over a line.
            assertTrue("jumped from $last to $now at $ms", now - last < 0.2f || ms in 3_796L..3_804L)
            last = now
        }
        assertEquals(5f, last, 0.001f)
    }

    @Test
    fun `arabic is told from other scripts`() {
        assertTrue(hasArabic("Mixed مع عربي"))
        assertFalse(hasArabic("Bring Me To Life"))
        assertFalse(hasArabic("אור"))
    }
}
