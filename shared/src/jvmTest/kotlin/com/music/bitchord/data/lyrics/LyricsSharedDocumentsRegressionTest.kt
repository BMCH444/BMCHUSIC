package com.music.bitchord.data.lyrics

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LyricsSharedDocumentsRegressionTest {

    @BeforeTest
    fun setUp() {
        LyricsRepository.clearCache()
    }

    @AfterTest
    fun tearDown() {
        LyricsRepository.clearCache()
    }

    @Test
    fun `all failing mirrors and providers do not crash lookup and report errors`() = runBlocking {
        val errors = ConcurrentHashMap.newKeySet<LyricsSource>()
        val cleanMisses = ConcurrentHashMap.newKeySet<LyricsSource>()

        val result = LyricsRepository.lyricsWithDocumentGetter(
            videoId = "launch_crash_repro_all_fail",
            title = "Bring Me To Life",
            artist = "Evanescence",
            durationMs = 237_000L,
            sources = setOf(LyricsSource.LYRICS_PLUS, LyricsSource.BETTER_LYRICS, LyricsSource.UNISON),
            order = listOf(LyricsSource.LYRICS_PLUS, LyricsSource.BETTER_LYRICS, LyricsSource.UNISON),
            onSourceResult = { source, hit -> if (hit == null) cleanMisses.add(source) },
            onSourceError = { source -> errors.add(source) },
            documentGetter = { url ->
                if (url.contains("atomix")) {
                    throw IOException("connect timed out")
                } else {
                    throw LyricsFetchException(statusCode = 502)
                }
            },
        )

        assertNull(result)
        assertEquals(
            setOf(LyricsSource.LYRICS_PLUS, LyricsSource.BETTER_LYRICS, LyricsSource.UNISON),
            errors,
        )
        assertTrue(cleanMisses.isEmpty(), "Failed HTTP/IO requests must report ERROR instead of clean miss")
    }

    @Test
    fun `partial LyricsPlus mirror failures and fallback provider errors still return valid lyrics`() = runBlocking {
        val errors = ConcurrentHashMap.newKeySet<LyricsSource>()
        val lyricsPlusJson = """{"lyrics":[{"time":1000,"duration":2500,"text":"Hello mirror"}]}"""

        val mirrorResult = LyricsRepository.lyricsWithDocumentGetter(
            videoId = "partial_mirror_success",
            title = "Mirror Test",
            artist = "Tester",
            durationMs = 180_000L,
            sources = setOf(LyricsSource.LYRICS_PLUS),
            order = listOf(LyricsSource.LYRICS_PLUS),
            onSourceError = { source -> errors.add(source) },
            documentGetter = { url ->
                if (url.contains("lyrics-plus-backend.vercel.app")) {
                    lyricsPlusJson
                } else if (url.contains("binimum")) {
                    throw IOException("timeout")
                } else {
                    throw LyricsFetchException(statusCode = 429)
                }
            },
        )

        assertNotNull(mirrorResult)
        assertEquals(LyricsSource.LYRICS_PLUS, mirrorResult.source)
        assertEquals("Hello mirror", mirrorResult.lines.first().text)
        assertTrue(LyricsSource.LYRICS_PLUS !in errors)

        LyricsRepository.clearCache()
        errors.clear()

        val unisonJson = """{"success":true,"data":{"lyrics":"[00:01.00]Hello Unison","format":"lrc","syncType":"linesync"}}"""
        val fallbackResult = LyricsRepository.lyricsWithDocumentGetter(
            videoId = "fallback_after_500",
            title = "Fallback Test",
            artist = "Tester",
            durationMs = 180_000L,
            sources = setOf(LyricsSource.BETTER_LYRICS, LyricsSource.UNISON),
            order = listOf(LyricsSource.BETTER_LYRICS, LyricsSource.UNISON),
            onSourceError = { source -> errors.add(source) },
            documentGetter = { url ->
                if (url.contains("unison.boidu.dev")) {
                    unisonJson
                } else {
                    throw LyricsFetchException(statusCode = 500)
                }
            },
        )

        assertNotNull(fallbackResult)
        assertEquals(LyricsSource.UNISON, fallbackResult.source)
        assertEquals("Hello Unison", fallbackResult.lines.first().text)
        assertTrue(LyricsSource.BETTER_LYRICS in errors)
    }

    @Test
    fun `cancelling first concurrent lookup preserves shared in-flight fetch for second caller`() = runBlocking {
        val fetches = AtomicInteger(0)
        val bothStarted = CountDownLatch(2)
        val getterEntered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val unisonJson = """{"success":true,"data":{"lyrics":"[00:02.00]Survives cancellation","format":"lrc","syncType":"linesync"}}"""

        val getter: (String) -> String? = { url ->
            if (url.contains("unison.boidu.dev")) {
                fetches.incrementAndGet()
                getterEntered.countDown()
                check(release.await(5, TimeUnit.SECONDS)) { "Timed out waiting for test latch" }
                unisonJson
            } else {
                throw LyricsFetchException(statusCode = 404)
            }
        }

        val job1 = async(Dispatchers.IO) {
            LyricsRepository.lyricsWithDocumentGetter(
                videoId = "concurrent_cancel_repro",
                title = "Concurrent Track",
                artist = "Tester",
                durationMs = 200_000L,
                sources = setOf(LyricsSource.UNISON),
                order = listOf(LyricsSource.UNISON),
                onSourceStarted = { bothStarted.countDown() },
                useCache = true,
                documentGetter = getter,
            )
        }
        val job2 = async(Dispatchers.IO) {
            LyricsRepository.lyricsWithDocumentGetter(
                videoId = "concurrent_cancel_repro",
                title = "Concurrent Track",
                artist = "Tester",
                durationMs = 200_000L,
                sources = setOf(LyricsSource.UNISON),
                order = listOf(LyricsSource.UNISON),
                onSourceStarted = { bothStarted.countDown() },
                useCache = true,
                documentGetter = getter,
            )
        }

        assertTrue(bothStarted.await(5, TimeUnit.SECONDS), "Both lookups did not start in time")
        assertTrue(getterEntered.await(5, TimeUnit.SECONDS), "Shared fetch did not start in time")
        // Ensure both waiters have registered under inFlightLock before cancelling caller 1.
        Thread.sleep(100)
        job1.cancel()
        release.countDown()

        val surviving = job2.await()
        assertNotNull(surviving)
        assertEquals(LyricsSource.UNISON, surviving.source)
        assertEquals("Survives cancellation", surviving.lines.first().text)
        assertEquals(1, fetches.get())
    }
}
