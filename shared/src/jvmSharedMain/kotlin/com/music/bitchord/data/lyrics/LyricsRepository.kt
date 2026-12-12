package com.music.bitchord.data.lyrics

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

/**
 * Where the player gets its lyrics.
 *
 * Sources tried in [order] — the user's own priority list in Settings,
 * defaulting to [LyricsSource.offered]; a [hidden][LyricsSource.hidden] one is
 * never asked, whatever the saved settings say:
 *
 *  - [LrcRed] — Apple Music TTML filed by ISRC, and the catalogue
 *    [BiniLyrics] itself answers from.
 *  - [BetterLyrics] and [BiniLyrics] — Apple Music TTML,
 *    per-syllable, from independent hosts so one having a bad day
 *    doesn't cost the timing.
 *  - [LyricsPlus] — the YouLy+ backend; finest timing of the lot, flakiest hosting.
 *  - [SimpMusicLyrics] — keyed on the video id, so it can't fetch the wrong edit.
 *  - [Unison] — contributed rather than licensed; thin, and occasionally the
 *    only place a track exists.
 *  - [LrcLib], [KuGou] — line-synced only, but between them
 *    almost always up, and [KuGou] carries a lot that the others don't.
 *
 * Every enabled source is asked *at the same time*, but their answers are
 * taken in [order]: the loop awaits them one at a time in that sequence, so a
 * lower-priority source finishing first never preempts one still pending
 * ahead of it. Asked one after another instead, a miss on each source would
 * cost its own round trip before the next was even tried, and a track with no
 * lyrics anywhere would spend the best part of a minute finding that out with
 * eight of them. Run together, a miss costs whatever the slowest one needed
 * to still be waited on took.
 *
 * A word-timed answer wins outright. Failing that, a line-timed one is taken
 * from the highest-priority source that had it — better a whole line lighting
 * up in sync than the right animation on lyrics that don't exist.
 *
 * ### Matching on the recording
 *
 * Everything above matches a *name*, and a name is ambiguous in a way that
 * matters: a single and its album cut share a title, an artist and very nearly
 * a length, and routinely differ in the words. An ISRC names one recording and
 * settles it. Two sources accept one — [BiniLyrics] and [LyricsPlus] — and
 * [BiniLyrics] is also the one that hands them out, reporting the ISRC of
 * whatever its own search matched.
 *
 * So the recording is settled *before* anybody is asked for words: one small
 * search against [BiniLyrics], whose answer is a name every other source can
 * use. It costs a round trip at the head of the lookup, which is why it is
 * capped at [IDENTIFY_TIMEOUT_MS] and why its result is kept against the video
 * id — a track asked about twice pays for this once. A downloaded or local file
 * can skip it entirely: its own tags name the recording, which is what the
 * [isrc] parameter is for.
 *
 * Only run when the user has [LyricsSource.BINI_LYRICS] enabled. It is a
 * request to a third party like any other, and a source somebody has turned off
 * is a source this app does not contact — not even for something it would only
 * use to help the sources they left on.
 */
object LyricsRepository {

    /** Lyrics, and which source they turned out to come from. */
    data class Result(val source: LyricsSource, val lines: List<LyricLine>)

    /**
     * [sources] is the user's pick from Settings; anything not in it is not
     * contacted at all. An empty set means no lyrics, which is the same answer
     * as switching the feature off. [order] is tried first-to-last; a source
     * missing from it (an upgrade that added one after the order was last
     * saved) falls in after everything named, in [LyricsSource]'s own order.
     *
     * [prioritizeSyllableSync] decides what happens once *something* has come
     * back: off, the highest-priority source's own answer is taken as-is,
     * word-synced or not — priority is priority, and second-guessing it with
     * more network calls after it has already answered is not what "first"
     * was supposed to mean. On, a merely line-synced answer is kept only as a
     * fallback, and the search keeps going through the rest of [order] for a
     * word-synced one, taking the top-priority source that has one.
     */
    /** Outcome of asking one provider for one track, before caching/ranking. */
    internal sealed interface FetchOutcome {
        data class Hit(val lines: List<LyricLine>) : FetchOutcome
        data object Miss : FetchOutcome
        data class Error(val cause: Throwable) : FetchOutcome
    }

    private data class ResultCacheKey(
        val videoId: String,
        val searchTitle: String,
        val searchArtist: String,
        val durationBucket: Long,
        val source: LyricsSource,
    )

    private class InFlightFetch(val deferred: Deferred<FetchOutcome>) {
        val waiters = AtomicInteger(0)
    }

    private val DEFAULT_DOCUMENT_GETTER: (String) -> String? = ::lyricsGetOrThrow
    private val fetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inFlightLock = Any()
    private val inFlightFetches = HashMap<ResultCacheKey, InFlightFetch>()
    private val sharedDocuments = SharedDocuments(fetchScope, DEFAULT_DOCUMENT_GETTER)

    private const val RESULT_CACHE_SIZE = 64
    private val resultCache: MutableMap<ResultCacheKey, FetchOutcome> = Collections.synchronizedMap(
        object : LinkedHashMap<ResultCacheKey, FetchOutcome>(RESULT_CACHE_SIZE, 0.75f, true) {
            override fun removeEldestEntry(eldest: Map.Entry<ResultCacheKey, FetchOutcome>) = size > RESULT_CACHE_SIZE
        },
    )

    fun clearCache() {
        resultCache.clear()
        val toCancel = synchronized(inFlightLock) {
            inFlightFetches.values.map { it.deferred }.also { inFlightFetches.clear() }
        }
        toCancel.forEach { it.cancel() }
        sharedDocuments.cancelAll()
        isrcs.clear()
    }

    suspend fun lyrics(
        videoId: String,
        title: String,
        artist: String,
        durationMs: Long,
        album: String? = null,
        sources: Set<LyricsSource> = LyricsSource.entries.toSet(),
        order: List<LyricsSource> = LyricsSource.entries,
        prioritizeSyllableSync: Boolean = false,
        isrc: String? = null,
        /** Called from the provider job itself, including for lazily-started providers. */
        onSourceStarted: ((LyricsSource) -> Unit)? = null,
        /**
         * Reports a completed provider attempt. A null result is a genuine miss;
         * a cancelled race loser is deliberately not reported as one.
         */
        onSourceResult: ((LyricsSource, Result?) -> Unit)? = null,
        /** Called when a provider fails due to network/timeout/HTTP error rather than a clean miss. */
        onSourceError: ((LyricsSource) -> Unit)? = null,
        /** Lets callers turn a cancelled race loser back into "not fetched". */
        onSourceCancelled: ((LyricsSource) -> Unit)? = null,
    ): Result? = lyricsWithDocumentGetter(
        videoId = videoId,
        title = title,
        artist = artist,
        durationMs = durationMs,
        album = album,
        sources = sources,
        order = order,
        prioritizeSyllableSync = prioritizeSyllableSync,
        isrc = isrc,
        onSourceStarted = onSourceStarted,
        onSourceResult = onSourceResult,
        onSourceError = onSourceError,
        onSourceCancelled = onSourceCancelled,
        documentGetter = DEFAULT_DOCUMENT_GETTER,
    )

    internal suspend fun lyricsWithDocumentGetter(
        videoId: String,
        title: String,
        artist: String,
        durationMs: Long,
        album: String? = null,
        sources: Set<LyricsSource> = LyricsSource.entries.toSet(),
        order: List<LyricsSource> = LyricsSource.entries,
        prioritizeSyllableSync: Boolean = false,
        isrc: String? = null,
        onSourceStarted: ((LyricsSource) -> Unit)? = null,
        onSourceResult: ((LyricsSource, Result?) -> Unit)? = null,
        onSourceError: ((LyricsSource) -> Unit)? = null,
        onSourceCancelled: ((LyricsSource) -> Unit)? = null,
        useCache: Boolean = true,
        documentGetter: (String) -> String? = DEFAULT_DOCUMENT_GETTER,
    ): Result? {
        val sequence = (order + LyricsSource.offered)
            .distinct()
            .filter { it in sources && !it.hidden }
        if (sequence.isEmpty()) return null

        val searchTitle = title.forLyricsSearch()
        val searchArtist = artist.artistForLyricsSearch()

        val known = isrc?.takeIf { it.isNotBlank() } ?: isrcs[videoId]
        val ownsDocuments = documentGetter !== DEFAULT_DOCUMENT_GETTER
        val documents = if (ownsDocuments) SharedDocuments(fetchScope, documentGetter) else sharedDocuments
        return try {
            val hit = if (known == null) {
                identify(videoId, searchTitle, searchArtist, durationMs, album, sequence, documents)
            } else {
                null
            }
            val recording = known ?: hit?.isrc?.takeIf { it.isNotBlank() }
            supervisorScope {
                lyricsWithOutcomes(
                    sequence = sequence,
                    videoId = videoId,
                    searchTitle = searchTitle,
                    searchArtist = searchArtist,
                    durationMs = durationMs,
                    prioritizeSyllableSync = prioritizeSyllableSync,
                    onSourceStarted = onSourceStarted,
                    onSourceResult = onSourceResult,
                    onSourceError = onSourceError,
                    onSourceCancelled = onSourceCancelled,
                    useCache = useCache,
                    fetchSource = { source ->
                        val found = fetch(
                            source,
                            videoId,
                            searchTitle,
                            searchArtist,
                            durationMs,
                            album,
                            recording,
                            hit,
                            documents::get,
                            documentGetter,
                        )
                        if (found != null) FetchOutcome.Hit(found) else FetchOutcome.Miss
                    },
                )
            }
        } finally {
            if (ownsDocuments && !useCache) documents.cancelAll()
        }
    }

    internal suspend fun lyricsWithOutcomes(
        sequence: List<LyricsSource>,
        videoId: String,
        searchTitle: String,
        searchArtist: String,
        durationMs: Long,
        prioritizeSyllableSync: Boolean,
        onSourceStarted: ((LyricsSource) -> Unit)? = null,
        onSourceResult: ((LyricsSource, Result?) -> Unit)? = null,
        onSourceError: ((LyricsSource) -> Unit)? = null,
        onSourceCancelled: ((LyricsSource) -> Unit)? = null,
        useCache: Boolean = true,
        fetchSource: suspend (LyricsSource) -> FetchOutcome,
    ): Result? = supervisorScope {
        val racing: List<Pair<LyricsSource, Deferred<Result?>>> = sequence.map { source ->
            val startMode = if (source == LyricsSource.GENIUS) CoroutineStart.LAZY else CoroutineStart.DEFAULT
            source to async(Dispatchers.IO, start = startMode) {
                onSourceStarted?.invoke(source)
                val cacheKey = ResultCacheKey(videoId, searchTitle, searchArtist, durationMs / 2000L, source)
                if (useCache) {
                    resultCache[cacheKey]?.let { cached ->
                        return@async when (cached) {
                            is FetchOutcome.Hit -> result(source, cached.lines).also { onSourceResult?.invoke(source, it) }
                            FetchOutcome.Miss -> {
                                onSourceResult?.invoke(source, null)
                                null
                            }
                            is FetchOutcome.Error -> null
                        }
                    }
                }
                try {
                    val outcome = if (useCache) {
                        awaitDeduped(cacheKey) { fetchSource(source) }
                    } else {
                        fetchSource(source)
                    }
                    when (outcome) {
                        is FetchOutcome.Hit -> {
                            val built = result(source, outcome.lines)
                            if (useCache) resultCache[cacheKey] = outcome
                            onSourceResult?.invoke(source, built)
                            built
                        }
                        FetchOutcome.Miss -> {
                            if (useCache) resultCache[cacheKey] = FetchOutcome.Miss
                            onSourceResult?.invoke(source, null)
                            null
                        }
                        is FetchOutcome.Error -> {
                            onSourceError?.invoke(source)
                            null
                        }
                    }
                } catch (cancelled: CancellationException) {
                    onSourceCancelled?.invoke(source)
                    throw cancelled
                } catch (_: LyricsFetchException) {
                    onSourceError?.invoke(source)
                    null
                } catch (_: java.io.IOException) {
                    onSourceError?.invoke(source)
                    null
                } catch (_: Exception) {
                    onSourceError?.invoke(source)
                    null
                }
            }
        }

        try {
            pick(racing.map { (source, job) -> source to suspend { job.await() } }, prioritizeSyllableSync)
        } finally {
            racing.forEach { it.second.cancel() }
        }
    }

    private suspend fun awaitDeduped(
        key: ResultCacheKey,
        block: suspend () -> FetchOutcome,
    ): FetchOutcome {
        val entry = synchronized(inFlightLock) {
            val existing = inFlightFetches[key]?.takeUnless { it.deferred.isCancelled }
            val active = existing ?: InFlightFetch(
                fetchScope.async(start = CoroutineStart.LAZY) {
                    try {
                        block()
                    } catch (c: CancellationException) {
                        throw c
                    } catch (e: Throwable) {
                        FetchOutcome.Error(e)
                    }
                },
            ).also { created ->
                inFlightFetches[key] = created
                created.deferred.invokeOnCompletion {
                    synchronized(inFlightLock) {
                        if (inFlightFetches[key] === created) inFlightFetches.remove(key)
                    }
                }
            }
            active.waiters.incrementAndGet()
            active
        }
        return try {
            entry.deferred.start()
            entry.deferred.await()
        } finally {
            val shouldCancel = synchronized(inFlightLock) {
                val remaining = entry.waiters.decrementAndGet()
                if (remaining <= 0) {
                    if (inFlightFetches[key] === entry) inFlightFetches.remove(key)
                    true
                } else {
                    false
                }
            }
            if (shouldCancel) entry.deferred.cancel()
        }
    }

    /**
     * The first word-synced result in [racing] order; failing that, the first
     * line-synced one; failing that, the first plain one. Without
     * [prioritizeSyllableSync], the first timed result wins outright.
     *
     * Plain and line-synced are kept apart: a plain result that happened to
     * arrive first must not shadow a line-synced one further down the order.
     */
    internal suspend fun pick(
        racing: List<Pair<LyricsSource, suspend () -> Result?>>,
        prioritizeSyllableSync: Boolean,
    ): Result? {
        var lineSynced: Result? = null
        var plain: Result? = null
        for ((source, await) in racing) {
            // If we already found a line-synced or better result, skip Genius completely
            if ((lineSynced ?: plain) != null && source == LyricsSource.GENIUS) continue

            val found = runCatching { await() }.getOrNull() ?: continue
            if (found.lines.any { it.isWordSynced }) return found
            if (found.lines.any { it.timeMs > 0 }) {
                if (!prioritizeSyllableSync) return found
                if (lineSynced == null) lineSynced = found
            } else if (plain == null) {
                plain = found
            }
        }
        return lineSynced ?: plain
    }

    private suspend fun fetch(
        source: LyricsSource,
        videoId: String,
        title: String,
        artist: String,
        durationMs: Long,
        album: String?,
        isrc: String?,
        /** What [identify] already found, where it ran; saves a second search. */
        hit: BiniLyrics.Hit?,
        /** Fetches a document once per lookup, however many sources want it. */
        get: suspend (String) -> String?,
        directGet: (String) -> String? = DEFAULT_DOCUMENT_GETTER,
    ): List<LyricLine>? {
        val found = when (source) {
            LyricsSource.LRC_RED -> LrcRed.lyrics(title, artist, durationMs, isrc, get)
            LyricsSource.BETTER_LYRICS -> BetterLyrics.lyrics(title, artist, durationMs, album, get)
            LyricsSource.BETTER_LYRICS_PORTATO -> BetterLyrics.portato(title, artist, durationMs, album, get)
            LyricsSource.LYRICS_PLUS -> LyricsPlus.lyrics(title, artist, durationMs, album, isrc, get)
            LyricsSource.BINI_LYRICS ->
                (hit?.let { BiniLyrics.lyricsFor(it, get) }
                    ?: BiniLyrics.lyrics(title, artist, durationMs, album, isrc, get))
                    ?.also { remember(videoId, it.isrc) }
                    ?.lines
            LyricsSource.UNISON -> Unison.lyrics(title, artist, durationMs, album, get)
            LyricsSource.SIMP_MUSIC -> SimpMusicLyrics.lyrics(videoId, durationMs, directGet)
            LyricsSource.YOUTUBE_TRANSCRIPT -> YouTubeTranscriptLyrics.lyricsOrThrow(videoId)
            LyricsSource.YOUTUBE_MUSIC -> YouTubeMusicLyrics.lyricsOrThrow(videoId)
            LyricsSource.LRCLIB -> LrcLib.lyricsOrThrow(title, artist, durationMs)
            LyricsSource.KUGOU -> KuGou.lyrics(title, artist, durationMs, album, directGet)
            LyricsSource.MEGALOBIZ -> Megalobiz.lyrics(title, artist)
            LyricsSource.GENIUS -> Genius.lyricsOrThrow(title, artist)
        }
        // An instrumental's "pure music, please enjoy" is no lyrics, whoever relays it.
        return found?.takeUnless(KuGou::isInstrumentalNotice)
    }

    /**
     * Whichever source won, its lines get the same last pass: the answering
     * vocal split off the lead so it can be drawn under it. Done here rather
     * than in each parser because most of them write it as a bracket and only
     * [TtmlLyrics] knows it structurally — [withBackgroundVocals] leaves that
     * one's own split alone.
     */
    private fun result(source: LyricsSource, lines: List<LyricLine>) =
        Result(source, lines.withBackgroundVocals())

    /**
     * Longest the lookup will wait to find out which recording this is.
     *
     * Short on purpose. Knowing the recording makes every match better, but not
     * knowing it only puts things back where they were a release ago, and a
     * lyrics panel sitting empty because one host is having a slow morning is a
     * worse failure than a fuzzy match.
     */
    private const val IDENTIFY_TIMEOUT_MS = 2_500L

    /**
     * The one request made before the race: which recording is this?
     *
     * Skipped entirely when the source that answers it is switched off, and
     * given up on rather than waited out — see [IDENTIFY_TIMEOUT_MS]. What it
     * finds is remembered, so a track pays for this once rather than once per
     * lookup, and the hit is handed back so [BiniLyrics] need not search twice.
     */
    private suspend fun identify(
        videoId: String,
        title: String,
        artist: String,
        durationMs: Long,
        album: String?,
        sequence: List<LyricsSource>,
        documents: SharedDocuments,
    ): BiniLyrics.Hit? {
        if (LyricsSource.BINI_LYRICS !in sequence) return null
        val hit = withTimeoutOrNull(IDENTIFY_TIMEOUT_MS) {
            try {
                BiniLyrics.identify(title, artist, durationMs, album) { documents.get(it) }
            } catch (c: CancellationException) {
                throw c
            } catch (_: Throwable) {
                null
            }
        }
        if (hit == null) return null
        remember(videoId, hit.isrc)
        return hit
    }

    /** How many recordings to keep in hand; see [isrcs]. */
    private const val REMEMBERED = 100

    /**
     * The recording behind a video id, once something has worked it out.
     *
     * Bounded, least-recently-used, and in memory only. This is a shortcut,
     * not a store: losing it costs one fuzzy match, which is what every lookup
     * did before any of this, and keeping it on disk would mean keeping a
     * wrong answer on disk too.
     */
    private val isrcs: MutableMap<String, String> = Collections.synchronizedMap(
        object : LinkedHashMap<String, String>(REMEMBERED, 0.75f, true) {
            override fun removeEldestEntry(eldest: Map.Entry<String, String>) = size > REMEMBERED
        },
    )

    private fun remember(videoId: String, isrc: String?) {
        if (isrc.isNullOrBlank() || videoId.isEmpty()) return
        isrcs.put(videoId, isrc)
    }

    /**
     * Documents fetched during one lookup, by URL, so two sources after the
     * same file make one request between them. That is the ordinary case, not
     * an edge: [BiniLyrics]' search answers with an [LrcRed] URL, and [LrcRed],
     * handed the ISRC that search found, asks for exactly that URL too.
     *
     * Each download runs in the lookup's own scope rather than the asking
     * source's, so the source that started it losing the race doesn't take
     * the other one's copy down with it; [cancel] ends whatever is left.
     */
    private class InFlightDocument(val deferred: Deferred<kotlin.Result<String?>>) {
        val waiters = AtomicInteger(0)
    }

    /**
     * Supervisor-backed, ref-counted document fetcher shared across concurrent lookups
     * and multiple providers asking for the same URL. HTTP/network failures return
     * [kotlin.Result.failure] inside the child [Deferred] so one failed mirror never
     * cancels sibling requests or the calling scope, and cancelling one waiter never
     * aborts an in-flight download still needed by another caller.
     */
    private class SharedDocuments(
        private val scope: CoroutineScope,
        private val getter: (String) -> String? = DEFAULT_DOCUMENT_GETTER,
    ) {
        private val lock = Any()
        private val inFlight = HashMap<String, InFlightDocument>()

        suspend fun get(url: String): String? {
            val entry = synchronized(lock) {
                val existing = inFlight[url]?.takeUnless { it.deferred.isCancelled }
                val active = existing ?: InFlightDocument(
                    scope.async(Dispatchers.IO, start = CoroutineStart.LAZY) {
                        try {
                            kotlin.Result.success(getter(url))
                        } catch (c: CancellationException) {
                            throw c
                        } catch (t: Throwable) {
                            kotlin.Result.failure(t)
                        }
                    },
                ).also { created ->
                    inFlight[url] = created
                    created.deferred.invokeOnCompletion {
                        synchronized(lock) {
                            if (inFlight[url] === created) inFlight.remove(url)
                        }
                    }
                }
                active.waiters.incrementAndGet()
                active
            }
            val outcome = try {
                entry.deferred.start()
                entry.deferred.await()
            } finally {
                val shouldCancel = synchronized(lock) {
                    val remaining = entry.waiters.decrementAndGet()
                    if (remaining <= 0) {
                        if (inFlight[url] === entry) inFlight.remove(url)
                        true
                    } else {
                        false
                    }
                }
                if (shouldCancel) entry.deferred.cancel()
            }
            return outcome.getOrThrow()
        }

        fun cancelAll() {
            val toCancel = synchronized(lock) {
                inFlight.values.map { it.deferred }.also { inFlight.clear() }
            }
            toCancel.forEach { it.cancel() }
        }
    }
}
