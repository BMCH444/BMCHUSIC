package com.music.bitchord

import com.music.bitchord.data.YouTubeThumbnailFallback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * Regression guard for audio-only playback and multi-tier cover thumbnail fallbacks.
 */
class StrictAudioOnlyTest {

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
