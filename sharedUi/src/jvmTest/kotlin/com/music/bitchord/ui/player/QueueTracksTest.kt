package com.music.bitchord.ui.player

import com.music.bitchord.data.model.QueueTier
import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueTracksTest {
    private fun song(id: String, tier: QueueTier = QueueTier.CONTEXT) =
        Song(videoId = id, title = id, artist = "Artist", thumbnailUrl = null, queueTier = tier)

    @Test
    fun `what comes next is sorted into sections by tier, keeping its place in the timeline`() {
        val tracks = splitQueue(
            listOf(song("old"), song("current"), song("manual", QueueTier.USER_QUEUE), song("album"), song("radio", QueueTier.AUTOPLAY)),
            currentIndex = 1,
        )
        assertEquals("current", tracks.nowPlaying?.song?.videoId)
        assertEquals(listOf(2), tracks.user.map { it.timelineIndex })
        assertEquals(listOf(3), tracks.context.map { it.timelineIndex })
        assertEquals(listOf(4), tracks.autoplay.map { it.timelineIndex })
    }

    @Test
    fun `tracks already played are left out`() {
        val tracks = splitQueue(listOf(song("a"), song("b"), song("c")), currentIndex = 2)
        assertTrue(tracks.user.isEmpty() && tracks.context.isEmpty() && tracks.autoplay.isEmpty())
    }

    @Test
    fun `one song queued several times has a key for each`() {
        val tracks = splitQueue(List(4) { song("same") }, currentIndex = 1)
        val rows = listOfNotNull(tracks.nowPlaying) + tracks.context
        assertEquals(listOf(1, 2, 3), rows.map { it.timelineIndex })
        assertEquals(rows.size, rows.map { it.key }.toSet().size)
    }

    @Test
    fun `an index outside the queue shows nothing`() {
        for ((queue, index) in listOf(emptyList<Song>() to 0, listOf(song("a")) to -1, listOf(song("a")) to 1)) {
            val tracks = splitQueue(queue, index)
            assertNull(tracks.nowPlaying)
            assertTrue(tracks.context.isEmpty())
        }
    }
}
