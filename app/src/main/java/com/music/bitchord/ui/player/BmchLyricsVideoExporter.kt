package com.music.bitchord.ui.player

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.media.MediaCodecList
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.provider.MediaStore
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.Clock
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.GaussianBlur
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultAssetLoaderFactory
import androidx.media3.transformer.DefaultDecoderFactory
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.music.bitchord.data.DebugLog as Log
import com.music.bitchord.data.model.Song
import com.music.bitchord.download.Downloads
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal sealed interface LyricsVideoExportError {
    data object MissingLyrics : LyricsVideoExportError
    data object TooShort : LyricsVideoExportError
    data object NoMediaSelected : LyricsVideoExportError
    data object MediaLoadFailed : LyricsVideoExportError
    data class InsufficientStorage(val requiredMb: Long, val availableMb: Long) : LyricsVideoExportError
    data object AudioUnavailable : LyricsVideoExportError
    data object Cancelled : LyricsVideoExportError
    data class Failed(val detail: String?) : LyricsVideoExportError
}

internal sealed interface LyricsVideoExportOutcome {
    data class Success(val file: File, val hasAudio: Boolean) : LyricsVideoExportOutcome
    data class Error(val reason: LyricsVideoExportError) : LyricsVideoExportOutcome
}

internal data class ResolvedVideoAudio(
    val factory: DataSource.Factory,
    val uri: Uri,
)

/**
 * Local Media3 Transformer pipeline for BMCH Lyrics Video Export.
 *
 * Uses [BmchLyricsVideoRenderer] inside a GL [BitmapOverlay] so every exported
 * MP4 frame matches the live preview pixel-for-pixel across all background styles
 * (`ANIMATED_COVER`, `GALLERY_IMAGE`, `GALLERY_VIDEO`, `SOLID_COLOR`) and
 * muxes cleanly with synced song audio when authorized.
 */
internal object BmchLyricsVideoExporter {
    private const val TAG = "BmchLyricsVideoExporter"
    private const val SHARE_FOLDER = "shared"
    private const val EXPORT_FILE_NAME = "bmchusic-lyrics-video.mp4"
    private const val BASE_PNG_NAME = "bmchusic-video-base.png"
    private const val VIDEO_MIME = "video/mp4"
    private const val PROGRESS_POLL_MS = 120L
    private const val MAX_VIDEO_REPEATS = 20
    private const val PROBE_TIMEOUT_MS = 5_000L

    /** Queries platform AVC codec capabilities to verify 60fps support at [resolution]/[aspectRatio]. */
    fun supports60FpsExport(
        resolution: LyricsVideoResolution,
        aspectRatio: LyricsVideoAspectRatio = LyricsVideoAspectRatio.PORTRAIT_9_16,
    ): Boolean = runCatching {
        val (w, h) = aspectRatio.dimensions(resolution)
        val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        list.codecInfos.any { info ->
            if (!info.isEncoder || MimeTypes.VIDEO_H264 !in info.supportedTypes) return@any false
            val caps = info.getCapabilitiesForType(MimeTypes.VIDEO_H264).videoCapabilities ?: return@any false
            caps.areSizeAndRateSupported(w, h, LyricsVideoFrameRate.FPS_60.fps.toDouble())
        }
    }.getOrDefault(false)

    /** Available bytes inside the app cache directory used for staging MP4 output. */
    fun availableCacheBytes(context: Context): Long = runCatching {
        val dir = context.cacheDir.apply { mkdirs() }
        StatFs(dir.absolutePath).availableBytes
    }.getOrDefault(Long.MAX_VALUE)

    /** Resolves an authorized audio-only source without involving video streams. */
    suspend fun resolveAuthorizedAudio(context: Context, song: Song): ResolvedVideoAudio? {
        val localCandidate = song.localUri ?: Downloads.savedUri(context, song.videoId)?.toString()
        if (localCandidate != null && isPlayableDirectAudioUri(context, localCandidate)) {
            return ResolvedVideoAudio(
                factory = DefaultDataSource.Factory(context),
                uri = localCandidate.toUri(),
            )
        }
        val opus = shareOpusFor(song) ?: return null
        return ResolvedVideoAudio(factory = opus.first, uri = opus.second)
    }

    /** True if an on-disk `file://` or `content://` uri points to a non-empty playable audio file. */
    private suspend fun isPlayableDirectAudioUri(context: Context, rawUri: String): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val parsed = rawUri.toUri()
                val lower = rawUri.lowercase()
                if (lower.endsWith(".bcdash") || lower.endsWith(".bchls") || lower.endsWith(".bin")) {
                    return@withContext false
                }
                when (parsed.scheme) {
                    "file" -> {
                        val f = File(parsed.path ?: return@withContext false)
                        f.isFile && f.length() > 0L
                    }
                    "content" -> {
                        context.contentResolver.openAssetFileDescriptor(parsed, "r")?.use { afd ->
                            afd.length != 0L
                        } == true
                    }
                    else -> false
                }
            }.getOrDefault(false)
        }

    internal suspend fun probeVideoDurationMs(context: Context, uriString: String): Long? {
        val fromRetriever = withContext(Dispatchers.IO) {
            runCatching {
                val mmr = MediaMetadataRetriever()
                try {
                    mmr.setDataSource(context, uriString.toUri())
                    mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                } finally {
                    runCatching { mmr.release() }
                }
            }.getOrNull()?.takeIf { it > 0L }
        }
        if (fromRetriever != null) return fromRetriever

        return withContext(Dispatchers.Main) {
            val player = ExoPlayer.Builder(context).build()
            try {
                withTimeoutOrNull(PROBE_TIMEOUT_MS) {
                    suspendCancellableCoroutine<Long?> { cont ->
                        player.addListener(object : Player.Listener {
                            override fun onPlaybackStateChanged(state: Int) {
                                if (state == Player.STATE_READY && cont.isActive) {
                                    cont.resume(player.duration.takeIf { it != C.TIME_UNSET && it > 0L })
                                }
                            }

                            override fun onPlayerError(error: PlaybackException) {
                                if (cont.isActive) cont.resume(null)
                            }
                        })
                        player.setMediaItem(MediaItem.fromUri(uriString))
                        player.prepare()
                    }
                }
            } finally {
                player.release()
            }
        }
    }

    internal suspend fun extractVideoPosterBitmap(context: Context, uriString: String): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                val mmr = MediaMetadataRetriever()
                try {
                    mmr.setDataSource(context, uriString.toUri())
                    mmr.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                } finally {
                    runCatching { mmr.release() }
                }
            }.getOrNull()
        }

    @androidx.annotation.OptIn(UnstableApi::class)
    suspend fun export(
        context: Context,
        request: LyricsVideoExportRequest,
        segment: LyricsVideoSegment,
        config: LyricsVideoExportConfig,
        onProgress: (Float) -> Unit,
    ): LyricsVideoExportOutcome {
        if (request.lines.isEmpty()) {
            return LyricsVideoExportOutcome.Error(LyricsVideoExportError.MissingLyrics)
        }
        if (request.durationMs in 1L until LYRICS_VIDEO_CLIP_MIN_MS &&
            segment.durationMs < LYRICS_VIDEO_CLIP_MIN_MS
        ) {
            return LyricsVideoExportOutcome.Error(LyricsVideoExportError.TooShort)
        }
        val needsCustomMedia = config.backgroundMode == LyricsVideoBackgroundMode.GALLERY_IMAGE ||
            config.backgroundMode == LyricsVideoBackgroundMode.GALLERY_VIDEO
        val customUri = config.customMediaUri?.takeIf { it.isNotBlank() }
        if (needsCustomMedia && customUri == null) {
            return LyricsVideoExportOutcome.Error(LyricsVideoExportError.NoMediaSelected)
        }

        val (outW, outH) = config.outputDimensions()
        val clipDurationMs = segment.durationMs.coerceIn(LYRICS_VIDEO_CLIP_MIN_MS, LYRICS_VIDEO_CLIP_MAX_MS)
        val estimatedBytes = estimateLyricsVideoRequiredBytes(
            resolution = config.resolution,
            frameRate = config.frameRate,
            durationMs = clipDurationMs,
            aspectRatio = config.aspectRatio,
        )
        val availableBytes = availableCacheBytes(context)
        if (availableBytes < estimatedBytes + LYRICS_VIDEO_STORAGE_HEADROOM_BYTES) {
            return LyricsVideoExportOutcome.Error(
                LyricsVideoExportError.InsufficientStorage(
                    requiredMb = ((estimatedBytes + LYRICS_VIDEO_STORAGE_HEADROOM_BYTES) / (1024L * 1024L)).coerceAtLeast(1L),
                    availableMb = (availableBytes / (1024L * 1024L)).coerceAtLeast(0L),
                ),
            )
        }

        val customImage = if (config.backgroundMode == LyricsVideoBackgroundMode.GALLERY_IMAGE && customUri != null) {
            BmchLyricsVideoRenderer.loadGalleryBitmap(context, customUri)
                ?: return LyricsVideoExportOutcome.Error(LyricsVideoExportError.MediaLoadFailed)
        } else {
            null
        }
        val galleryVideoDurationMs = if (config.backgroundMode == LyricsVideoBackgroundMode.GALLERY_VIDEO && customUri != null) {
            probeVideoDurationMs(context, customUri)
                ?: return LyricsVideoExportOutcome.Error(LyricsVideoExportError.MediaLoadFailed)
        } else {
            null
        }

        val resolvedAudio = if (config.includeAudio) {
            resolveAuthorizedAudio(context, request.song)
                ?: return LyricsVideoExportOutcome.Error(LyricsVideoExportError.AudioUnavailable)
        } else {
            null
        }

        val shareDir = File(context.cacheDir, SHARE_FOLDER).apply { mkdirs() }
        val basePng = File(shareDir, BASE_PNG_NAME)
        val outFile = File(shareDir, EXPORT_FILE_NAME)
        val partialFile = File(shareDir, "$EXPORT_FILE_NAME.tmp")

        var renderer: BmchLyricsVideoRenderer? = null
        var overlay: ExportFrameOverlay? = null
        val isVideoBg = config.backgroundMode == LyricsVideoBackgroundMode.GALLERY_VIDEO && customUri != null

        try {
            renderer = BmchLyricsVideoRenderer.prepare(
                context = context,
                spec = BmchLyricsVideoRenderSpec(
                    song = request.song,
                    artworkUrl = request.artworkUrl,
                    durationMs = request.durationMs,
                    lines = request.lines,
                    translatedLines = request.translatedLines,
                    showTranslation = config.includeTranslation,
                    showWatermark = config.includeWatermark,
                    blurUnfocusedLines = config.blurUnfocusedLines,
                    animatedBackdrop = config.animatedBackdrop,
                    lyricsOffsetMs = request.lyricsOffsetMs,
                    width = outW,
                    height = outH,
                    backgroundMode = config.backgroundMode,
                    customMediaUri = customUri,
                    customPreviewBitmap = customImage,
                    solidColorArgb = config.solidColorArgb,
                    backgroundBlur = config.backgroundBlur,
                    backgroundDim = config.backgroundDim,
                    lyricFontScale = config.lyricFontScale,
                    drawBackground = !isVideoBg,
                ),
            )
            overlay = ExportFrameOverlay(
                renderer = renderer,
                segmentStartMs = segment.startMs,
                width = outW,
                height = outH,
                transparentBackground = isVideoBg,
            )

            val videoSequence = if (isVideoBg && customUri != null && galleryVideoDurationMs != null) {
                val videoEffectsList = buildList {
                    add(Presentation.createForWidthAndHeight(outW, outH, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP))
                    val blurSigma = config.backgroundBlur.coerceIn(0f, 1f) * 26f
                    if (blurSigma >= 1f) {
                        val qW = ((outW / 4) and 1.inv()).coerceAtLeast(32)
                        val qH = ((outH / 4) and 1.inv()).coerceAtLeast(32)
                        add(Presentation.createForWidthAndHeight(qW, qH, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP))
                        add(GaussianBlur(blurSigma))
                        add(Presentation.createForWidthAndHeight(outW, outH, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP))
                    }
                    val dimScale = (1f - config.backgroundDim.coerceIn(0f, 0.85f)).coerceIn(0.15f, 1f)
                    if (dimScale < 0.99f) {
                        add(RgbAdjustment.Builder().setRedScale(dimScale).setGreenScale(dimScale).setBlueScale(dimScale).build())
                    }
                }
                val gpuBgEffects = Effects(emptyList(), videoEffectsList)
                val fullVideoItem = EditedMediaItem.Builder(MediaItem.fromUri(customUri))
                    .setRemoveAudio(true)
                    .setFrameRate(config.frameRate.fps)
                    .setEffects(gpuBgEffects)
                    .build()
                if (resolvedAudio != null) {
                    EditedMediaItemSequence.Builder(fullVideoItem).setIsLooping(true).build()
                } else {
                    val singleLen = galleryVideoDurationMs.coerceAtLeast(1_000L)
                    val wholeRepeats = (clipDurationMs / singleLen).toInt().coerceIn(0, MAX_VIDEO_REPEATS)
                    val remainderMs = (clipDurationMs - wholeRepeats * singleLen).coerceAtLeast(0L)
                    val items = ArrayList<EditedMediaItem>(wholeRepeats + 1)
                    repeat(wholeRepeats) { items += fullVideoItem }
                    if (remainderMs >= 200L || items.isEmpty()) {
                        val clipEnd = (if (remainderMs >= 200L) remainderMs else clipDurationMs).coerceAtMost(singleLen)
                        items += EditedMediaItem.Builder(
                            MediaItem.Builder()
                                .setUri(customUri)
                                .setClippingConfiguration(
                                    MediaItem.ClippingConfiguration.Builder()
                                        .setStartPositionMs(0L)
                                        .setEndPositionMs(clipEnd.coerceAtLeast(200L))
                                        .build(),
                                )
                                .build(),
                        )
                            .setRemoveAudio(true)
                            .setFrameRate(config.frameRate.fps)
                            .setEffects(gpuBgEffects)
                            .build()
                    }
                    EditedMediaItemSequence.Builder(items).build()
                }
            } else {
                withContext(Dispatchers.IO) {
                    val blank = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply {
                        eraseColor(Color.BLACK)
                    }
                    basePng.outputStream().use { blank.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    blank.recycle()
                }
                val stillItem = EditedMediaItem.Builder(
                    MediaItem.Builder()
                        .setUri(Uri.fromFile(basePng))
                        .setMimeType(MimeTypes.IMAGE_PNG)
                        .setImageDurationMs(clipDurationMs)
                        .build(),
                )
                    .setFrameRate(config.frameRate.fps)
                    .setEffects(
                        Effects(
                            emptyList(),
                            listOf(
                                Presentation.createForWidthAndHeight(
                                    outW,
                                    outH,
                                    Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP,
                                ),
                            ),
                        ),
                    )
                    .build()
                EditedMediaItemSequence.Builder(stillItem).build()
            }

            val sequences = mutableListOf(videoSequence)
            var songSourceFactory: MediaSource.Factory = DefaultMediaSourceFactory(context)
            if (resolvedAudio != null) {
                val audioClip = EditedMediaItem.Builder(
                    MediaItem.Builder()
                        .setUri(resolvedAudio.uri)
                        .setTag(AudioMarker)
                        .setClippingConfiguration(
                            MediaItem.ClippingConfiguration.Builder()
                                .setStartPositionMs(segment.startMs.coerceAtLeast(0L))
                                .setEndPositionMs((segment.startMs + clipDurationMs).coerceAtLeast(segment.startMs + 500L))
                                .build(),
                        )
                        .build(),
                )
                    .setRemoveVideo(true)
                    .build()
                sequences += EditedMediaItemSequence.Builder(audioClip).build()
                songSourceFactory = DefaultMediaSourceFactory(resolvedAudio.factory)
            }

            val composition = Composition.Builder(sequences)
                .setEffects(Effects(emptyList(), listOf(OverlayEffect(listOf(overlay)))))
                .build()

            val ratioScale = if (config.aspectRatio == LyricsVideoAspectRatio.SQUARE_1_1) 0.72 else 1.0
            val fpsScale = if (config.frameRate == LyricsVideoFrameRate.FPS_60) 1.35 else 1.0
            val bitrate = (config.resolution.bitrateBps30Fps * fpsScale * ratioScale)
                .toInt()
                .coerceAtLeast(3_000_000)

            partialFile.delete()
            val error = runTransformer(
                context = context,
                composition = composition,
                songSourceFactory = songSourceFactory,
                outFile = partialFile,
                bitrate = bitrate,
                onProgress = onProgress,
            )

            if (error == null && partialFile.exists() && partialFile.length() > 0L) {
                outFile.delete()
                if (!partialFile.renameTo(outFile)) {
                    withContext(Dispatchers.IO) {
                        partialFile.copyTo(outFile, overwrite = true)
                        partialFile.delete()
                    }
                }
                return LyricsVideoExportOutcome.Success(outFile, hasAudio = resolvedAudio != null)
            }
            partialFile.delete()
            return LyricsVideoExportOutcome.Error(error ?: LyricsVideoExportError.Failed(null))
        } catch (_: CancellationException) {
            partialFile.delete()
            return LyricsVideoExportOutcome.Error(LyricsVideoExportError.Cancelled)
        } catch (t: Throwable) {
            Log.w(TAG, "Lyrics video export crashed", t)
            partialFile.delete()
            return LyricsVideoExportOutcome.Error(LyricsVideoExportError.Failed(t.message))
        } finally {
            withContext(NonCancellable) {
                runCatching { basePng.delete() }
                runCatching { overlay?.releaseBitmap() }
                runCatching { renderer?.dispose() }
                runCatching {
                    if (customImage != null && !customImage.isRecycled) customImage.recycle()
                }
            }
        }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    private suspend fun runTransformer(
        context: Context,
        composition: Composition,
        songSourceFactory: MediaSource.Factory,
        outFile: File,
        bitrate: Int,
        onProgress: (Float) -> Unit,
    ): LyricsVideoExportError? = withContext(Dispatchers.Main.immediate) {
        suspendCancellableCoroutine { cont ->
            val mainHandler = Handler(Looper.getMainLooper())
            val progressHolder = ProgressHolder()
            val finished = AtomicBoolean(false)
            lateinit var transformer: Transformer

            val poll = object : Runnable {
                override fun run() {
                    if (finished.get() || !cont.isActive) return
                    val state = runCatching { transformer.getProgress(progressHolder) }.getOrNull()
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgress((progressHolder.progress / 100f).coerceIn(0f, 1f))
                    }
                    mainHandler.postDelayed(this, PROGRESS_POLL_MS)
                }
            }

            transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .setAssetLoaderFactory(
                    DefaultAssetLoaderFactory(
                        context,
                        DefaultDecoderFactory.Builder(context).build(),
                        Clock.DEFAULT,
                        ExportRoutingSourceFactory(DefaultMediaSourceFactory(context), songSourceFactory),
                        DataSourceBitmapLoader(context),
                    ),
                )
                .setEncoderFactory(
                    DefaultEncoderFactory.Builder(context)
                        .setRequestedVideoEncoderSettings(
                            VideoEncoderSettings.Builder().setBitrate(bitrate).build(),
                        )
                        .build(),
                )
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (!finished.compareAndSet(false, true)) return
                        mainHandler.removeCallbacks(poll)
                        onProgress(1f)
                        if (cont.isActive) cont.resume(null)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException,
                    ) {
                        if (!finished.compareAndSet(false, true)) return
                        mainHandler.removeCallbacks(poll)
                        Log.w(TAG, "Transformer export error", exportException)
                        if (cont.isActive) {
                            val code = exportException.errorCode
                            val err = if (code == ExportException.ERROR_CODE_IO_UNSPECIFIED ||
                                code == ExportException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                                code == ExportException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                                code == ExportException.ERROR_CODE_IO_FILE_NOT_FOUND
                            ) {
                                LyricsVideoExportError.AudioUnavailable
                            } else {
                                LyricsVideoExportError.Failed(exportException.message)
                            }
                            cont.resume(err)
                        }
                    }
                })
                .build()

            transformer.start(composition, outFile.path)
            mainHandler.postDelayed(poll, PROGRESS_POLL_MS)

            cont.invokeOnCancellation {
                if (finished.compareAndSet(false, true)) {
                    val cancelBlock = Runnable {
                        mainHandler.removeCallbacks(poll)
                        runCatching { transformer.cancel() }
                    }
                    if (Looper.myLooper() == Looper.getMainLooper()) {
                        cancelBlock.run()
                    } else {
                        mainHandler.post(cancelBlock)
                    }
                }
            }
        }
    }

    /** Copies exported [video] into `Movies/BMCHUSIC` with a unique timestamped filename. */
    suspend fun saveToGallery(context: Context, video: File, songTitle: String): Boolean =
        withContext(Dispatchers.IO) {
            if (!video.exists() || video.length() <= 0L) return@withContext false
            val safeSlug = songTitle.trim()
                .replace(Regex("[^\\p{L}\\p{N}\\s_-]"), "")
                .replace(Regex("\\s+"), "-")
                .trim('-')
                .ifEmpty { "track" }
                .take(40)
            val fileName = "bmchusic-lyrics-${safeSlug}-${System.currentTimeMillis()}.mp4"
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val resolver = context.contentResolver
                    val values = ContentValues().apply {
                        put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Video.Media.MIME_TYPE, VIDEO_MIME)
                        put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/BMCHUSIC")
                        put(MediaStore.Video.Media.IS_PENDING, 1)
                    }
                    val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                        ?: error("MediaStore insert returned null")
                    try {
                        val written = resolver.openOutputStream(uri)?.use { sink ->
                            video.inputStream().use { it.copyTo(sink) }
                        } ?: error("Output stream unavailable")
                        check(written == video.length()) { "Short write to gallery" }
                        val updated = resolver.update(
                            uri,
                            ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) },
                            null,
                            null,
                        )
                        check(updated == 1) { "Failed to publish gallery item" }
                    } catch (e: Throwable) {
                        runCatching { resolver.delete(uri, null, null) }
                        throw e
                    }
                } else {
                    @Suppress("DEPRECATION")
                    val dir = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                        "BMCHUSIC",
                    )
                    dir.mkdirs()
                    video.copyTo(File(dir, fileName), overwrite = true)
                }
                true
            }.getOrDefault(false)
        }

    @androidx.annotation.OptIn(UnstableApi::class)
    private class ExportFrameOverlay(
        private val renderer: BmchLyricsVideoRenderer,
        private val segmentStartMs: Long,
        width: Int,
        height: Int,
        private val transparentBackground: Boolean,
    ) : BitmapOverlay() {
        private val lock = Any()
        private val released = AtomicBoolean(false)
        private val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        private val releasedFallback by lazy { Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888) }
        private val canvas = Canvas(bitmap)
        private var lastElapsedMs = Long.MIN_VALUE

        override fun getBitmap(presentationTimeUs: Long): Bitmap {
            synchronized(lock) {
                if (released.get() || bitmap.isRecycled) return releasedFallback
                val elapsedMs = (presentationTimeUs / 1_000L).coerceAtLeast(0L)
                if (elapsedMs != lastElapsedMs) {
                    bitmap.eraseColor(if (transparentBackground) Color.TRANSPARENT else Color.BLACK)
                    renderer.drawFrame(canvas, elapsedMs, segmentStartMs)
                    lastElapsedMs = elapsedMs
                }
                return bitmap
            }
        }

        fun releaseBitmap() {
            synchronized(lock) {
                released.set(true)
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }
    }

    private object AudioMarker

    @androidx.annotation.OptIn(UnstableApi::class)
    private class ExportRoutingSourceFactory(
        private val plain: MediaSource.Factory,
        private val song: MediaSource.Factory,
    ) : MediaSource.Factory {
        override fun setDrmSessionManagerProvider(provider: DrmSessionManagerProvider): MediaSource.Factory = apply {
            plain.setDrmSessionManagerProvider(provider)
            song.setDrmSessionManagerProvider(provider)
        }

        override fun setLoadErrorHandlingPolicy(policy: LoadErrorHandlingPolicy): MediaSource.Factory = apply {
            plain.setLoadErrorHandlingPolicy(policy)
            song.setLoadErrorHandlingPolicy(policy)
        }

        override fun getSupportedTypes(): IntArray = plain.supportedTypes

        override fun createMediaSource(mediaItem: MediaItem): MediaSource =
            if (mediaItem.localConfiguration?.tag === AudioMarker) song.createMediaSource(mediaItem)
            else plain.createMediaSource(mediaItem)
    }
}
