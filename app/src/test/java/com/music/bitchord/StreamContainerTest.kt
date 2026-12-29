package com.music.bitchord

import com.music.bitchord.playback.StreamContainer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamContainerTest {
    @Test
    fun `only a playlist address is taken for a live broadcast`() {
        assertTrue(StreamContainer.isPlaylist("https://manifest.googlevideo.com/api/manifest/hls_playlist/id/x"))
        assertTrue(StreamContainer.isPlaylist("https://example.test/live.m3u8?token=1"))
        assertFalse(StreamContainer.isPlaylist("https://rr1.googlevideo.com/videoplayback?itag=251&clen=3"))
    }

    @Test
    fun `reopening gives the item another address and keeps what it names`() {
        assertEquals("bitchord://watch?v=abc&hls=1", StreamContainer.markedForHls("bitchord://watch?v=abc"))
        assertEquals("bitchord://watch?hls=1", StreamContainer.markedForHls("bitchord://watch"))
    }

    @Test
    fun `an item is marked only once`() {
        val marked = StreamContainer.markedForHls("bitchord://watch?v=abc")
        assertEquals(marked, StreamContainer.markedForHls(marked))
    }
}
