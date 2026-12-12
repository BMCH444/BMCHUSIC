package com.music.bitchord.data.lyrics

import com.music.bitchord.data.Http
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Shared plumbing for the lyric providers.
 *
 * They are all raced against each other by [LyricsRepository], so a provider
 * that hangs holds up the whole lookup. [LYRICS_TIMEOUT_SECONDS] is deliberately
 * far shorter than [Http]'s stream-oriented timeouts: a lyric that arrives
 * after the second chorus is of no use to anyone, and the fallbacks behind it
 * are the better answer.
 */
private const val LYRICS_TIMEOUT_SECONDS = 6L

internal const val LYRICS_AGENT = "BitChord (https://github.com/bitchord)"

val lyricsJson = Json { ignoreUnknownKeys = true; isLenient = true }

internal class LyricsFetchException(
    val statusCode: Int? = null,
    cause: Throwable? = null,
) : IOException(statusCode?.let { "HTTP $it" } ?: cause?.message ?: "Lyrics request failed", cause)

internal val lyricsHttpClient by lazy {
    // Derived from the shared client, so the connection pool and DNS stay
    // common — only the deadline differs.
    Http.client.newBuilder()
        .callTimeout(LYRICS_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .connectTimeout(3, TimeUnit.SECONDS)
        .build()
}

/**
 * Body of a successful GET, null for a clean "not found" response (204/404/410),
 * or throws [LyricsFetchException] for network failures, timeouts, rate limits,
 * and 5xx errors so callers can distinguish errors from empty misses.
 */
internal fun lyricsGetOrThrow(url: String): String? {
    val request = Request.Builder().url(url)
        .header("User-Agent", LYRICS_AGENT)
        .header("Accept", "application/json")
        .build()
    try {
        lyricsHttpClient.newCall(request).execute().use { response ->
            return when {
                response.isSuccessful -> response.body?.string()
                response.code == 404 || response.code == 204 || response.code == 410 -> null
                else -> throw LyricsFetchException(statusCode = response.code)
            }
        }
    } catch (e: LyricsFetchException) {
        throw e
    } catch (e: IOException) {
        throw LyricsFetchException(cause = e)
    }
}

/** Body of a successful GET, or null for any failure at all. */
internal fun lyricsGet(url: String): String? = runCatching { lyricsGetOrThrow(url) }.getOrNull()
