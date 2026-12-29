package com.music.bitchord.ui.video

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.Clock
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.Presentation
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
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
import com.music.bitchord.data.model.Song
import com.music.bitchord.download.Downloads
import com.music.bitchord.playback.AudioCache
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** Where a clip's sound is read from. */
class ClipAudio(val source: DataSource.Factory, val uri: Uri)

/** The clip can't be written because the phone is nearly full: [freeMb] is what is left. */
class NoRoomException(val freeMb: Long) : Exception()

/** The song's sound couldn't be read while the clip was being made. */
class ClipAudioException(cause: Throwable) : Exception(cause)

@OptIn(UnstableApi::class)
object LyricsVideoExporter {
    private const val TAG = "LyricsVideo"
    private const val MIME = "video/mp4"
    private const val BITRATE = 10_000_000
    const val NEEDED_MB = 100L

    /** The song's own file when the phone has one, or what the player streams. Null when it has neither. */
    suspend fun audioFor(context: Context, song: Song): ClipAudio? {
        (song.localUri?.toUri() ?: Downloads.savedUri(context, song.videoId))?.let {
            return ClipAudio(DefaultDataSource.Factory(context), it)
        }
        return AudioCache.shareSource(song.videoId)?.let { (source, uri) -> ClipAudio(source, uri) }
    }

    /** Makes the video, and returns the file it is in. Cancelling stops it and leaves nothing behind. */
    suspend fun export(
        context: Context,
        painter: LyricsVideoPainter,
        clip: Clip,
        audio: ClipAudio?,
        onProgress: (Float) -> Unit,
    ): File {
        val folder = File(context.cacheDir, "shared").apply { mkdirs() }
        val free = folder.usableSpace / (1024 * 1024)
        if (free < NEEDED_MB) throw NoRoomException(free)
        val out = File(folder, "lyrics.mp4")
        val blank = File(folder, "lyrics-blank.png")
        try {
            withContext(Dispatchers.IO) {
                blank.outputStream().use {
                    Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it)
                }
            }
            transform(context, composition(painter, clip, audio, Uri.fromFile(blank)), audio, out, onProgress)
            return out
        } catch (e: Throwable) {
            out.delete()
            throw e
        } finally {
            blank.delete()
        }
    }

    /** A blank picture held for as long as the clip lasts, with the painter's frames laid over it, beside the sound. */
    private fun composition(painter: LyricsVideoPainter, clip: Clip, audio: ClipAudio?, blank: Uri): Composition {
        val picture = EditedMediaItem.Builder(
            MediaItem.Builder().setUri(blank).setMimeType(MimeTypes.IMAGE_PNG).setImageDurationMs(clip.lengthMs).build(),
        )
            .setFrameRate(CLIP_FPS)
            .setEffects(
                Effects(
                    emptyList(),
                    listOf<Effect>(
                        Presentation.createForWidthAndHeight(
                            painter.width, painter.height, Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP,
                        ),
                    ),
                ),
            )
            .build()
        val sequences = mutableListOf(EditedMediaItemSequence.Builder(picture).build())
        if (audio != null) {
            val cut = MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(clip.startMs)
                .setEndPositionMs(clip.endMs)
                .build()
            val sound = EditedMediaItem.Builder(
                MediaItem.Builder().setUri(audio.uri).setClippingConfiguration(cut).build(),
            )
                .setRemoveVideo(true)
                .build()
            sequences += EditedMediaItemSequence.Builder(sound).build()
        }
        return Composition.Builder(sequences)
            .setEffects(Effects(emptyList(), listOf<Effect>(OverlayEffect(listOf(Frames(painter, clip.startMs))))))
            .build()
    }

    private suspend fun transform(
        context: Context,
        composition: Composition,
        audio: ClipAudio?,
        out: File,
        onProgress: (Float) -> Unit,
    ) = withContext(Dispatchers.Main) {
        // Only the sound goes through this: the picture is read by the bitmap loader.
        val sounds = DefaultMediaSourceFactory(audio?.source ?: DefaultDataSource.Factory(context))
        val transformer = Transformer.Builder(context)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .setAssetLoaderFactory(
                DefaultAssetLoaderFactory(
                    context,
                    DefaultDecoderFactory.Builder(context).build(),
                    Clock.DEFAULT,
                    sounds,
                    DataSourceBitmapLoader(context),
                ),
            )
            .setEncoderFactory(
                DefaultEncoderFactory.Builder(context)
                    .setRequestedVideoEncoderSettings(VideoEncoderSettings.Builder().setBitrate(BITRATE).build())
                    .build(),
            )
            .build()
        coroutineScope {
            val progress = launch {
                val holder = ProgressHolder()
                while (true) {
                    delay(150)
                    if (transformer.getProgress(holder) == Transformer.PROGRESS_STATE_AVAILABLE) onProgress(holder.progress / 100f)
                }
            }
            suspendCancellableCoroutine { waiting ->
                transformer.addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) = waiting.resume(Unit)

                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        Log.w(TAG, "Couldn't make the clip", exportException)
                        // The only thing read from outside the app's own folder is the song.
                        val sound = exportException.errorCode in ExportException.ERROR_CODE_IO_UNSPECIFIED..<ExportException.ERROR_CODE_DECODER_INIT_FAILED
                        waiting.resumeWithException(if (sound) ClipAudioException(exportException) else exportException)
                    }
                })
                transformer.start(composition, out.path)
                waiting.invokeOnCancellation { Handler(Looper.getMainLooper()).post(transformer::cancel) }
            }
            progress.cancel()
        }
    }

    fun shareIntent(context: Context, video: File): Intent =
        Intent(Intent.ACTION_SEND)
            .setType(MIME)
            .putExtra(Intent.EXTRA_STREAM, FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", video))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

    /** Copies [video] into the phone's Movies folder. False when it couldn't. */
    suspend fun save(context: Context, video: File, title: String): Boolean = withContext(Dispatchers.IO) {
        val slug = title.replace(Regex("[^\\p{L}\\p{N}]+"), "-").trim('-').take(40).ifEmpty { "song" }
        val name = "lyrics-$slug-${System.currentTimeMillis()}.mp4"
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val row = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, name)
                    put(MediaStore.Video.Media.MIME_TYPE, MIME)
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/$FOLDER")
                    put(MediaStore.Video.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = checkNotNull(resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, row))
                try {
                    checkNotNull(resolver.openOutputStream(uri)).use { into -> video.inputStream().use { it.copyTo(into) } }
                    resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
                } catch (e: Throwable) {
                    resolver.delete(uri, null, null)
                    throw e
                }
            } else {
                @Suppress("DEPRECATION")
                val movies = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES)
                video.copyTo(File(File(movies, FOLDER), name))
            }
        }.onFailure { Log.w(TAG, "Couldn't save the clip", it) }.isSuccess
    }

    private const val FOLDER = "BMCHUSIC"

    /** Hands the painter's frames to the video, one for each moment asked about. */
    private class Frames(private val painter: LyricsVideoPainter, private val startMs: Long) : BitmapOverlay() {
        private val bitmap = Bitmap.createBitmap(painter.width, painter.height, Bitmap.Config.ARGB_8888)
        private val canvas = Canvas(bitmap)
        private var drawn = C.TIME_UNSET

        override fun getBitmap(presentationTimeUs: Long): Bitmap {
            if (presentationTimeUs != drawn) {
                painter.draw(canvas, startMs + presentationTimeUs / 1_000)
                drawn = presentationTimeUs
            }
            return bitmap
        }
    }
}
