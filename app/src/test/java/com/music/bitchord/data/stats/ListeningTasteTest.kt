package com.music.bitchord.data.stats

import com.music.bitchord.data.model.ArtistRef
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class ListeningTasteTest {

    private val month = StoredBucket(
        month = "2026-12",
        tracks = listOf(
            TrackEntry(id = "a", title = "Little", ms = 10),
            TrackEntry(id = "b", title = "Most", artist = "X", artistId = "UCx", album = "Y", albumId = "MPREy", art = "u", ms = 30),
            TrackEntry(id = "c", title = "Some", ms = 20),
        ),
        artists = listOf(NameEntry(name = "Quiet", ms = 1), NameEntry(name = "Loud", id = "UCl", ms = 9)),
    )

    @Test
    fun `the most played come first and the rest are left out`() {
        val taste = ListeningStats.tasteOf(month, artists = 1, songs = 2)
        assertEquals(listOf(ArtistRef(name = "Loud", browseId = "UCl")), taste.artists)
        assertEquals(listOf("b", "c"), taste.songs.map { it.videoId })
    }

    @Test
    fun `a song keeps what the player needs to open its pages`() {
        val song = ListeningStats.tasteOf(month, artists = 0, songs = 1).songs.single()
        assertEquals(listOf("Most", "X", "UCx", "Y", "MPREy", "u"), listOf(song.title, song.artist, song.artistId, song.albumName, song.albumId, song.thumbnailUrl))
    }

    @Test
    fun `a month with nothing in it is an empty taste`() {
        assertEquals(ListeningStats.Taste(emptyList(), emptyList()), ListeningStats.tasteOf(null, artists = 10, songs = 5))
    }

    @Test
    fun `months written by earlier versions still load`() {
        val old = """{"month":"2026-10","tracks":[{"id":"a","ms":5,"days":{"2026-10-02":{"ms":5,"plays":1}}}],
            "trackDays":{"2026-10-02":{"ms":5,"plays":1}},"artistDays":{},"albumDays":{}}"""
        val read = Json { ignoreUnknownKeys = true }.decodeFromString(StoredBucket.serializer(), old)
        assertEquals("a" to 5L, read.tracks.single().let { it.id to it.ms })
    }
}
