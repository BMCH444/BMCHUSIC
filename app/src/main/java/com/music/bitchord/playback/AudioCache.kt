package com.music.bitchord.playback

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheKeyFactory
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.ContentMetadataMutations
import androidx.media3.datasource.cache.SimpleCache
import com.music.bitchord.data.TrackLog
import com.music.bitchord.data.innertube.StreamResolver
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.AudioQuality
import com.music.bitchord.download.Downloads
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap

/** How much of the queue to fetch ahead of the track playing. */
enum class PrefetchMode { FULL, LIGHT, OFF }

internal fun resolvePrefetchMode(ecoActive: Boolean, metered: Boolean?): PrefetchMode = when {
    ecoActive -> PrefetchMode.OFF
    metered == true -> PrefetchMode.LIGHT
    else -> PrefetchMode.FULL
}

/**
 * The stream a cache entry was filled from. Two streams of one track are
 * different files, so an entry may only ever be continued by the same one.
 */
internal data class StreamStamp(val itag: String, val length: Long) {
    companion object {
        /** Read off a googlevideo URL's own `itag` and `clen`; null when it carries neither. */
        fun of(itag: String?, clen: String?): StreamStamp? {
            val length = clen?.toLongOrNull()?.takeIf { it > 0 } ?: return null
            return StreamStamp(itag?.takeIf(String::isNotBlank) ?: return null, length)
        }
    }
}

/** Whether bytes of [offered] may be written after those already held from [held]. */
internal fun canContinue(held: StreamStamp?, offered: StreamStamp?, cachedBytes: Long): Boolean =
    cachedBytes <= 0 || held == null || held == offered

/** The resolve landed on a different file from the one this track's cache entry holds. */
internal class MixedStreamException(videoId: String) :
    IOException("the stream for $videoId is not the one its cached part came from")

/**
 * On-disk cache of the audio itself, and the read-ahead that fills it.
 *
 * Everything played is written to disk on the way through, so seeking back is
 * a file read; the next track is fetched whole before it is reached, so it
 * starts at once and seeks freely.
 *
 * Keyed by videoId, not by URL: googlevideo URLs expire within hours and
 * differ between resolves of the same track. [CacheDataSource] sits outside
 * the resolving data source, so it sees the original `bitchord://watch?v=<id>`
 * request and a cache hit never resolves a URL at all.
 */
@UnstableApi
object AudioCache {

    private const val TAG = "BitChord"

    private val evictor = DynamicLruCacheEvictor(AppSettings.DEFAULT_CACHE_LIMIT_BYTES)

    /** The opening of the next track, fetched before the rest of it: about 50 seconds. */
    private const val PRELOAD_BYTES = 1L * 1024 * 1024

    /**
     * Size of each range the whole-track fetch asks for. Ranges, not one long
     * read: googlevideo paces a continuous response down to playback speed,
     * and serves bounded ranges at line rate.
     */
    private const val CHUNK_BYTES = 2L * 1024 * 1024

    /**
     * Risked before a whole [CHUNK_BYTES]. A cache entry has one writer; when
     * the player holds it, [CacheDataSource] quietly streams from the network
     * and writes nothing, and a small read finds that out cheaply.
     */
    private const val LOCK_PROBE_BYTES = 64L * 1024

    /** Leaves the player's opening burst alone, and collapses a run of skips into one fetch. */
    private const val PREFETCH_DELAY_MS = 8_000L

    /** How long to leave the player alone with an entry before trying again. */
    private const val RETRY_DELAY_MS = 5_000L
    private const val MAX_ATTEMPTS = 4

    /**
     * How many tracks past the next one get their stream URL resolved ahead of
     * time. One: extraction does not share out when run concurrently, and
     * several at once would hold up the track being waited on.
     */
    private const val QUEUE_LOOKAHEAD = 1

    /** How many upcoming tracks are worth gathering for [prefetchQueue]. */
    const val QUEUE_DEPTH = QUEUE_LOOKAHEAD + 1

    private const val COPY_BUFFER_BYTES = 64 * 1024
    private const val CACHE_DIR_NAME = "audio_cache"
    private const val LEGACY_CACHE_DIR_NAME = "audio"
    private const val CACHE_STATE_PREFS = "audio_cache_state"
    private const val KEY_CACHE_FORMAT = "cache_format"

    /**
     * Bumped only by a build that changes what a key means or how its bytes
     * are laid out: it empties the cache for everyone who updates. 2 dropped
     * the entries that held other sources' files.
     */
    private const val CACHE_FORMAT = 2

    private const val LOW_SUFFIX = "#low"
    private const val META_ITAG = "bitchord_itag"
    private const val META_LENGTH = "bitchord_clen"
    private const val META_LOUDNESS = "bitchord_loudness_db"

    private lateinit var cache: SimpleCache
    private lateinit var appContext: Context
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    /**
     * Kept in the app's no-backup files directory. Android empties `cacheDir`
     * whenever storage runs low, which used to take every cached song at once.
     */
    fun init(context: Context) {
        appContext = context.applicationContext
        evictor.maxBytes = AppSettings.audioCacheLimitBytes.value
        val dir = File(context.noBackupFilesDir, CACHE_DIR_NAME)
        val databaseProvider = StandaloneDatabaseProvider(context)
        val legacy = File(context.cacheDir, LEGACY_CACHE_DIR_NAME)
        if (legacy.isDirectory) {
            runCatching { SimpleCache.delete(legacy, databaseProvider) }
                .onFailure { legacy.deleteRecursively() }
        }
        cache = SimpleCache(dir, evictor, databaseProvider)
        val state = context.getSharedPreferences(CACHE_STATE_PREFS, Context.MODE_PRIVATE)
        if (state.getInt(KEY_CACHE_FORMAT, 0) != CACHE_FORMAT) {
            cache.keys.toList().forEach { runCatching { cache.removeResource(it) } }
            state.edit().clear().putInt(KEY_CACHE_FORMAT, CACHE_FORMAT).apply()
        }
        // A SimpleCache can only be opened once per process, so the ceiling
        // moves by changing this evictor rather than by reopening the cache.
        scope.launch {
            AppSettings.audioCacheLimitBytes.collect { maxBytes ->
                evictor.maxBytes = maxBytes
                evictor.applyNow(cache)
            }
        }
    }

    /** Drops everything on disk. */
    fun clear(onComplete: () -> Unit = {}) {
        cancel()
        scope.launch {
            cache.keys.toList().forEach { runCatching { cache.removeResource(it) } }
            withContext(Dispatchers.Main) { onComplete() }
        }
    }

    /**
     * Throws away what is held for the track [uri] plays, so the next open
     * fetches it again from the top. For when what is on disk is the problem:
     * a half-written entry, or one that cannot be continued.
     *
     * Runs on the caller's thread, so the old bytes are gone before the track
     * is opened again. Call it off the main thread.
     *
     * @param keepComplete spare an entry that is on disk in full, for a
     *   failure that was the network's rather than the file's.
     */
    fun discard(uri: Uri, keepComplete: Boolean = false) {
        val videoId = mediaIdIn(uri) ?: return
        chosenKeys.remove(videoId)
        for (key in listOf(videoId, videoId + LOW_SUFFIX)) {
            if (keepComplete && isComplete(key)) continue
            runCatching { cache.removeResource(key) }
                .onFailure { TrackLog.d(TAG, "cache entry $key still in use: ${it.message}", about = videoId) }
        }
    }

    // ---- Keys ---------------------------------------------------------------

    /**
     * The entry each track is being read from. Picked when a track is opened
     * from its start and held for the reads after it, so a setting changed in
     * the middle of a song cannot move the rest of it to another file.
     */
    private val chosenKeys = ConcurrentHashMap<String, String>()

    private val keyFactory = CacheKeyFactory { spec ->
        val videoId = mediaIdIn(spec.uri)
        when {
            videoId == null -> spec.key ?: spec.uri.toString()
            spec.position > 0 -> chosenKeys.getOrPut(videoId) { keyFor(videoId) }
            else -> keyFor(videoId).also {
                if (chosenKeys.size >= MAX_CHOSEN) chosenKeys.clear()
                chosenKeys[videoId] = it
            }
        }
    }

    private const val MAX_CHOSEN = 64

    /**
     * The low-quality copy of a track is a file of its own. A complete copy in
     * the other quality is used when it is the better one, or when there is no
     * connection to fetch the wanted one with.
     */
    private fun keyFor(videoId: String): String {
        val low = videoId + LOW_SUFFIX
        val wantsLow = AppSettings.effectiveAudioQuality == AudioQuality.LOW
        val (wanted, other) = if (wantsLow) low to videoId else videoId to low
        return when {
            isComplete(wanted) -> wanted
            isComplete(other) && (wantsLow || isOffline()) -> other
            else -> wanted
        }
    }

    private fun isComplete(key: String): Boolean = runCatching {
        val length = ContentMetadata.getContentLength(cache.getContentMetadata(key))
        length > 0 && cache.isCached(key, 0, length)
    }.getOrDefault(false)

    /** Whether the device has no usable connection right now. */
    fun isOffline(): Boolean {
        if (!::appContext.isInitialized) return false
        val connectivity = appContext.getSystemService(ConnectivityManager::class.java) ?: return false
        val capabilities = runCatching { connectivity.getNetworkCapabilities(connectivity.activeNetwork) }
            .getOrNull()
        return capabilities?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) != true
    }

    // ---- What an entry holds ------------------------------------------------

    /**
     * Called by the resolver with the stream it is about to read [spec] from.
     *
     * @throws MixedStreamException when the entry already holds part of a
     *   different file; writing this one after it would corrupt both.
     */
    internal fun admit(spec: DataSpec, videoId: String, url: Uri, loudnessDb: Double?) {
        if (!::cache.isInitialized) return
        val key = spec.key ?: return
        val offered = StreamStamp.of(url.getQueryParameter("itag"), url.getQueryParameter("clen"))
        val metadata = cache.getContentMetadata(key)
        val held = StreamStamp.of(
            metadata.get(META_ITAG, null as String?),
            metadata.get(META_LENGTH, 0L).toString(),
        )
        val cached = cache.getCachedBytes(key, 0, C.LENGTH_UNSET.toLong())
        if (!canContinue(held, offered, cached)) throw MixedStreamException(videoId)
        val changes = ContentMetadataMutations()
        offered?.let { changes.set(META_ITAG, it.itag).set(META_LENGTH, it.length) }
        loudnessDb?.let { changes.set(META_LOUDNESS, it.toString()) }
        runCatching { cache.applyContentMetadataMutations(key, changes) }
    }

    /** YouTube's loudness figure for [videoId], kept with its audio for plays that never resolve. */
    fun loudnessDbOf(videoId: String): Double? {
        if (!::cache.isInitialized) return null
        return listOf(videoId, videoId + LOW_SUFFIX).firstNotNullOfOrNull { key ->
            runCatching { cache.getContentMetadata(key).get(META_LOUDNESS, null as String?) }
                .getOrNull()?.toDoubleOrNull()
        }
    }

    // ---- Saving a cached copy -----------------------------------------------

    /** A track that is on disk in full, ready to be copied out by [copyOut]. */
    class CompleteCopy(
        internal val key: String,
        val length: Long,
        /** The file extension its container is saved under: `webm` or `m4a`. */
        val extension: String,
    )

    /** The best complete copy of [videoId] on disk, so saving it needs no network. */
    fun completeCopyOf(videoId: String): CompleteCopy? {
        if (!::cache.isInitialized || videoId.isBlank()) return null
        return listOf(videoId, videoId + LOW_SUFFIX).firstNotNullOfOrNull { key ->
            if (!isComplete(key)) return@firstNotNullOfOrNull null
            val length = ContentMetadata.getContentLength(cache.getContentMetadata(key))
            containerOf(key)?.let { CompleteCopy(key, length, it) }
        }
    }

    /** The container of the entry [key], from the magic at its very start. */
    private fun containerOf(key: String): String? {
        val head = cache.getCachedSpans(key).firstOrNull { it.position == 0L && it.isCached }?.file ?: return null
        val magic = ByteArray(CONTAINER_MAGIC_BYTES)
        val read = runCatching { head.inputStream().use { it.read(magic) } }.getOrDefault(-1)
        return if (read < magic.size) null else cachedContainerOf(magic)
    }

    /** Writes [copy] to [sink] from disk alone, never the network. */
    suspend fun copyOut(
        copy: CompleteCopy,
        sink: OutputStream,
        onProgress: (written: Long, total: Long) -> Unit,
    ) = withContext(Dispatchers.IO) {
        // No upstream factory, so anything not on disk fails rather than streams.
        val source = CacheDataSource.Factory().setCache(cache).createDataSource()
        val spec = DataSpec.Builder()
            .setUri(Uri.parse("bitchord://cache"))
            .setKey(copy.key)
            .setLength(copy.length)
            .build()
        try {
            source.open(spec)
            val buffer = ByteArray(COPY_BUFFER_BYTES)
            var written = 0L
            while (written < copy.length) {
                ensureActive()
                val read = source.read(buffer, 0, buffer.size)
                if (read == C.RESULT_END_OF_INPUT) break
                sink.write(buffer, 0, read)
                written += read
                onProgress(written, copy.length)
            }
            if (written < copy.length) throw IOException("cached copy ended at $written of ${copy.length} bytes")
        } finally {
            source.close()
        }
    }

    // ---- Playback -----------------------------------------------------------

    /**
     * Wraps [upstream] so every track played is written to disk on the way
     * through, and anything already there is served without a request. Files on
     * the device, and a live broadcast's playlists and segments, go straight
     * through.
     */
    fun playbackFactory(upstream: DataSource.Factory): DataSource.Factory = DataSource.Factory {
        val cached = cacheFactory(upstream).setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR).createDataSource()
        val direct = upstream.createDataSource()
        object : DataSource {
            private var active: DataSource = cached

            override fun addTransferListener(transferListener: TransferListener) {
                cached.addTransferListener(transferListener)
                direct.addTransferListener(transferListener)
            }

            override fun open(dataSpec: DataSpec): Long {
                val cacheable = mediaIdIn(dataSpec.uri) != null && !StreamContainer.isReopened(dataSpec.uri)
                active = if (cacheable) cached else direct
                return active.open(dataSpec)
            }

            override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
                active.read(buffer, offset, length)

            override fun getUri(): Uri? = active.uri

            override fun getResponseHeaders(): Map<String, List<String>> = active.responseHeaders

            override fun close() = active.close()
        }
    }

    private fun cacheFactory(upstream: DataSource.Factory) = CacheDataSource.Factory()
        .setCache(cache)
        .setUpstreamDataSourceFactory(upstream)
        .setCacheKeyFactory(keyFactory)

    /** Set once the player exists; read-ahead resolves streams the same way. */
    private var upstreamFactory: DataSource.Factory? = null

    fun setUpstream(factory: DataSource.Factory) {
        upstreamFactory = factory
    }

    /**
     * A reader over [videoId]'s audio for the lyrics video to cut the song
     * from, and the URI to open it with. Null until the player's upstream exists.
     */
    fun shareSource(videoId: String): Pair<DataSource.Factory, Uri>? {
        val upstream = upstreamFactory ?: return null
        if (!::cache.isInitialized) return null
        return playbackFactory(upstream) to watchUri(videoId)
    }

    private fun watchUri(videoId: String): Uri = Uri.parse("bitchord://watch?v=$videoId")

    // ---- Read-ahead ---------------------------------------------------------

    private var job: Job? = null
    private var pendingQueue: List<String> = emptyList()

    /**
     * Gets the queue ahead of the one playing warmed up, in play order: the
     * first track's audio, whole, then only the stream URL of the one after.
     * Never the track playing — the player already holds that entry.
     *
     * Called freely: naming the queue already in hand does nothing, and a
     * different one replaces it.
     */
    fun prefetchQueue(upcoming: List<String>) {
        val mode = resolvePrefetchMode(
            ecoActive = AppSettings.effectiveEcoMode.value,
            metered = AppSettings.meteredConnection.value,
        )
        if (mode == PrefetchMode.OFF) {
            cancel()
            return
        }
        val videoIds = (if (mode == PrefetchMode.LIGHT) upcoming.take(1) else upcoming)
            // Files on the device, and tracks already downloaded, play from there.
            .filter { "://" !in it && it !in Downloads.saved.value }
        if (videoIds == pendingQueue) return
        pendingQueue = videoIds
        job?.cancel()
        val next = videoIds.firstOrNull() ?: return
        job = scope.launch {
            delay(PREFETCH_DELAY_MS)
            launch(TrackLog.about(next)) {
                fetch(next, 0, PRELOAD_BYTES)
                fetchWhole(next)
            }
            for (id in videoIds.drop(1).take(QUEUE_LOOKAHEAD)) {
                runCatching { StreamResolver.resolve(id) }
                    .onFailure { TrackLog.d(TAG, "queue warm-up skipped $id: ${it.message}", about = id) }
            }
        }
    }

    /** Stops reading ahead, for when playback stops. */
    fun cancel() {
        pendingQueue = emptyList()
        job?.cancel()
        job = null
    }

    /**
     * Gets the whole of [videoId] onto disk. A pass that caches nothing means
     * the player now owns the entry; a few spaced retries cover the hand-over,
     * and then it is left alone.
     */
    private suspend fun fetchWhole(videoId: String) {
        repeat(MAX_ATTEMPTS) {
            if (pendingQueue.firstOrNull() != videoId || cacheWholeOnce(videoId)) return
            delay(RETRY_DELAY_MS)
        }
    }

    /** @return true once every range of [videoId] is on disk. */
    private suspend fun cacheWholeOnce(videoId: String): Boolean {
        val total = runCatching { StreamResolver.contentLength(videoId) }.getOrNull() ?: return false
        var position = 0L
        while (position < total) {
            if (pendingQueue.firstOrNull() != videoId) return false
            val length = minOf(CHUNK_BYTES, total - position)
            if (!fetch(videoId, position, length)) return false
            position += length
        }
        return true
    }

    /** Pulls a range of [videoId] into the cache. @return whether it is now on disk. */
    private suspend fun fetch(videoId: String, position: Long, length: Long): Boolean {
        val upstream = upstreamFactory ?: return false
        val key = keyFor(videoId)
        fun held(bytes: Long) = cache.getCachedBytes(key, position, bytes) >= bytes
        if (held(length)) return true
        if (length > LOCK_PROBE_BYTES) {
            pull(upstream, key, videoId, position, LOCK_PROBE_BYTES)
            if (!held(LOCK_PROBE_BYTES)) return false
        }
        pull(upstream, key, videoId, position, length)
        return held(length)
    }

    private suspend fun pull(
        upstream: DataSource.Factory,
        key: String,
        videoId: String,
        position: Long,
        length: Long,
    ) {
        val spec = DataSpec.Builder().setUri(watchUri(videoId)).setPosition(position).setLength(length).build()
        // Pinned to the key [fetch] measures, whatever the quality setting does meanwhile.
        val source = cacheFactory(upstream).setCacheKeyFactory { key }.createDataSource()
        val writer = CacheWriter(source, spec, /* temporaryBuffer = */ null, /* listener = */ null)
        runCatching {
            withContext(Dispatchers.IO) {
                // CacheWriter blocks in a read loop and checks this flag between
                // reads; cancelling the coroutine alone would leave it running.
                val handle = coroutineContext.job.invokeOnCompletion { writer.cancel() }
                try {
                    writer.cache()
                } finally {
                    handle.dispose()
                }
            }
        }.onFailure { TrackLog.d(TAG, "read-ahead stopped for $key: ${it.message}", about = videoId) }
    }
}

/** How many leading bytes [cachedContainerOf] needs to tell the containers apart. */
internal const val CONTAINER_MAGIC_BYTES = 12

/** The extension a cached file is saved under, from its first bytes, or null when it is not audio. */
internal fun cachedContainerOf(magic: ByteArray): String? {
    if (magic.size < CONTAINER_MAGIC_BYTES) return null
    val webm = magic[0] == 0x1A.toByte() && magic[1] == 0x45.toByte() &&
        magic[2] == 0xDF.toByte() && magic[3] == 0xA3.toByte()
    return when {
        webm -> "webm"
        String(magic, 4, 4, Charsets.US_ASCII) == "ftyp" -> "m4a"
        else -> null
    }
}
