package com.music.bitchord.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** One cache entry must never be written from two different files. */
class StreamStampTest {
    private val opus = StreamStamp("251", 4_000_000)

    @Test
    fun `a stamp needs both the format and the length`() {
        assertEquals(opus, StreamStamp.of("251", "4000000"))
        assertNull(StreamStamp.of(null, "4000000"))
        assertNull(StreamStamp.of("", "4000000"))
        assertNull(StreamStamp.of("251", null))
        assertNull(StreamStamp.of("251", "0"))
        assertNull(StreamStamp.of("251", "many"))
    }

    @Test
    fun `the same file continues what is already cached`() {
        assertTrue(canContinue(held = opus, offered = opus.copy(), cachedBytes = 1_000))
    }

    @Test
    fun `another format or another length does not`() {
        assertFalse(canContinue(opus, StreamStamp("140", 4_000_000), cachedBytes = 1_000))
        assertFalse(canContinue(opus, StreamStamp("251", 3_999_999), cachedBytes = 1_000))
        assertFalse(canContinue(opus, null, cachedBytes = 1_000))
    }

    @Test
    fun `an empty entry takes any file`() {
        assertTrue(canContinue(opus, StreamStamp("140", 1), cachedBytes = 0))
        assertTrue(canContinue(null, null, cachedBytes = 0))
    }
}
