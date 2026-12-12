package com.music.bitchord

import com.music.bitchord.data.YouTubeThumbnailFallback
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.playback.MusicOnlyPlayback
import com.music.bitchord.ui.components.VideoThumbnails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression guard ensuring BMCHUSIC enforces strict audio-only playback,
 * full-screen artwork presentation, and multi-tier cover thumbnail fallbacks.
 */
class StrictAudioOnlyTest {

    @Test
    fun `music-only mode never shows a video surface`() {
        assertFalse(MusicOnlyPlayback.showsPicture("dQw4w9WgXcQ"))
        assertFalse(MusicOnlyPlayback.showsPicture(""))
    }

    @Test
    fun `full-screen cover art and square thumbnails remain permanently active`() {
        assertTrue(AppSettings.fullBleedArtwork.value)
        assertTrue(VideoThumbnails.square)
    }

    @Test
    fun `thumbnail fallback walks progressively down YouTube resolutions`() {
        val url = "https://i.ytimg.com/vi/abc123XYZ00/maxresdefault.jpg"
        val fallback = "https://i.ytimg.com/vi/abc123XYZ00/hqdefault.jpg"
        val chain = YouTubeThumbnailFallback.highResChain(url, fallback)
        assertEquals(
            listOf(
                "https://i.ytimg.com/vi/abc123XYZ00/maxresdefault.jpg",
                "https://i.ytimg.com/vi/abc123XYZ00/hq720.jpg",
                "https://i.ytimg.com/vi/abc123XYZ00/sddefault.jpg",
                "https://i.ytimg.com/vi/abc123XYZ00/hqdefault.jpg",
            ),
            chain,
        )
    }

    @Test
    fun `removed music video surface classes are no longer present`() {
        val deletedClasses = listOf(
            "com.music.bitchord.ui.components.MusicVideoPlayerKt",
            "com.music.bitchord.ui.player.MusicVideoLayoutKt",
        )
        deletedClasses.forEach { fqcn ->
            val loaded = runCatching { Class.forName(fqcn) }.isSuccess
            assertFalse("$fqcn should be removed in strict audio-only mode", loaded)
        }
    }
}
