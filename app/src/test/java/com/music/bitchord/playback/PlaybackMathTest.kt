package com.music.bitchord.playback

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class PlaybackMathTest {
    @Test
    fun `a loud track is turned down by what it is over`() {
        assertEquals(0.5012f, loudnessVolume(6.0), 0.0001f)
    }

    @Test
    fun `a quiet or unmeasured track is left alone`() {
        assertEquals(1f, loudnessVolume(-4.0))
        assertEquals(1f, loudnessVolume(0.0))
        assertEquals(1f, loudnessVolume(null))
    }

    @Test
    fun `a wild measurement cannot silence the music`() {
        assertEquals(loudnessVolume(15.0), loudnessVolume(80.0))
    }

    @Test
    fun `the resolver's own error is found behind the wrappers`() {
        val ours = MixedStreamException("abc")
        assertSame(ours, RuntimeException(IOException(ours)).causeOf<MixedStreamException>())
        assertNull(RuntimeException(IOException()).causeOf<MixedStreamException>())
    }
}
