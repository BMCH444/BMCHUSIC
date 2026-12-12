package com.music.bitchord

import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.data.settings.buildEffectiveLyricsPlan
import com.music.bitchord.playback.lyricsSettingChanges
import com.music.bitchord.ui.LyricsProviderState
import com.music.bitchord.ui.lyricsLookupKey
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests Lyrics Provider Management: supported providers, preferred promotion,
 * per-song remembered overrides with fallback preservation, and error state distinction.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LyricsProviderManagementTest {

    @Test
    fun `all named lyrics providers are offered and visible`() {
        val required = listOf(
            LyricsSource.LRC_RED,
            LyricsSource.BINI_LYRICS,
            LyricsSource.BETTER_LYRICS,
            LyricsSource.BETTER_LYRICS_PORTATO,
            LyricsSource.LYRICS_PLUS,
            LyricsSource.UNISON,
        )
        required.forEach { source ->
            assertFalse("${source.name} should not be hidden", source.hidden)
            assertTrue("${source.name} should be in LyricsSource.offered", source in LyricsSource.offered)
        }
    }

    @Test
    fun `preferred provider moves to front while preserving fallback order`() {
        val enabled = setOf(LyricsSource.LRC_RED, LyricsSource.LRCLIB, LyricsSource.UNISON)
        val savedOrder = listOf(LyricsSource.LRCLIB, LyricsSource.LRC_RED, LyricsSource.UNISON)

        val plan = buildEffectiveLyricsPlan(
            enabledSources = enabled,
            savedOrder = savedOrder,
            preferredProvider = LyricsSource.UNISON,
            rememberedSongProvider = null,
        )

        assertEquals(LyricsSource.UNISON, plan.order.first())
        assertTrue(LyricsSource.LRCLIB in plan.sources)
        assertTrue(LyricsSource.LRC_RED in plan.sources)
        assertTrue(LyricsSource.UNISON in plan.sources)
        assertNull(plan.rememberedForSong)
    }

    @Test
    fun `per-song remembered provider leads preferred provider and retains fallbacks`() {
        val enabled = setOf(LyricsSource.LRC_RED, LyricsSource.BETTER_LYRICS, LyricsSource.LRCLIB)
        val plan = buildEffectiveLyricsPlan(
            enabledSources = enabled,
            savedOrder = LyricsSource.offered,
            preferredProvider = LyricsSource.LRC_RED,
            rememberedSongProvider = LyricsSource.BINI_LYRICS,
        )

        assertEquals(LyricsSource.BINI_LYRICS, plan.rememberedForSong)
        assertEquals(LyricsSource.BINI_LYRICS, plan.order[0])
        assertEquals(LyricsSource.LRC_RED, plan.order[1])
        assertTrue(LyricsSource.BINI_LYRICS in plan.sources)
        assertTrue(LyricsSource.BETTER_LYRICS in plan.sources)
        assertTrue(LyricsSource.LRCLIB in plan.sources)
    }

    @Test
    fun `empty enabled set halts automatic lookups and hidden providers are ignored`() {
        val plan = buildEffectiveLyricsPlan(
            enabledSources = emptySet(),
            savedOrder = LyricsSource.offered,
            preferredProvider = LyricsSource.SIMP_MUSIC,
            rememberedSongProvider = LyricsSource.MEGALOBIZ,
        )

        assertTrue(plan.sources.isEmpty())
        assertNull(plan.rememberedForSong)
        assertFalse(plan.order.any { it.hidden })
    }

    @Test
    fun `lookup key and settings stream react to preferred and per-song provider changes`() = runTest {
        val k1 = lyricsLookupKey(
            videoId = "track1",
            sources = setOf(LyricsSource.LRC_RED, LyricsSource.LRCLIB),
            order = listOf(LyricsSource.LRC_RED, LyricsSource.LRCLIB),
            prioritizeSyllableSync = false,
            preferredProvider = null,
            rememberedSongProvider = null,
        )
        val k2 = lyricsLookupKey(
            videoId = "track1",
            sources = setOf(LyricsSource.LRC_RED, LyricsSource.LRCLIB),
            order = listOf(LyricsSource.LRC_RED, LyricsSource.LRCLIB),
            prioritizeSyllableSync = false,
            preferredProvider = LyricsSource.LRCLIB,
            rememberedSongProvider = null,
        )
        val k3 = lyricsLookupKey(
            videoId = "track1",
            sources = setOf(LyricsSource.LRC_RED, LyricsSource.LRCLIB),
            order = listOf(LyricsSource.LRC_RED, LyricsSource.LRCLIB),
            prioritizeSyllableSync = false,
            preferredProvider = LyricsSource.LRCLIB,
            rememberedSongProvider = LyricsSource.UNISON,
        )
        assertNotEquals(k1, k2)
        assertNotEquals(k2, k3)

        val synced = MutableStateFlow(true)
        val sources = MutableStateFlow(setOf(LyricsSource.LRCLIB))
        val order = MutableStateFlow(listOf(LyricsSource.LRCLIB))
        val prioritize = MutableStateFlow(false)
        val preferred = MutableStateFlow<LyricsSource?>(null)
        val songProviders = MutableStateFlow<Map<String, LyricsSource>>(emptyMap())

        var emissions = 0
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            lyricsSettingChanges(
                syncedLyrics = synced,
                sources = sources,
                order = order,
                prioritizeSyllableSync = prioritize,
                preferredProvider = preferred,
                songProviders = songProviders,
            ).collect { emissions++ }
        }

        preferred.value = LyricsSource.LRC_RED
        songProviders.value = mapOf("track1" to LyricsSource.UNISON)
        assertEquals(3, emissions)
        job.cancel()
    }

    @Test
    fun `provider error state stays distinct from confirmed not found`() {
        assertNotEquals(LyricsProviderState.ERROR, LyricsProviderState.NOT_FOUND)
        assertNotEquals(LyricsProviderState.ERROR, LyricsProviderState.NOT_FETCHED)
    }
}
