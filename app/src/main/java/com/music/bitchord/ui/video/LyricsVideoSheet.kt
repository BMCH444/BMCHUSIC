package com.music.bitchord.ui.video

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.graphics.withScale
import com.music.bitchord.R
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsTranslation
import com.music.bitchord.ui.components.AppSheet
import com.music.bitchord.ui.components.ChoiceBar
import com.music.bitchord.ui.components.SheetRow
import com.music.bitchord.ui.player.LyricsVideoExportRequest
import java.io.File
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Makes a short video of a song's words: pick the moment and the look, then save it or send it. */
@Composable
fun LyricsVideoSheet(request: LyricsVideoExportRequest, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // The lyrics can outlast what the player knows of the song's length.
    val duration = remember(request) { maxOf(request.durationMs, request.lines.maxOf { maxOf(it.timeMs, it.endMs) }) }
    var look by remember { mutableStateOf(ClipLook()) }
    var clip by remember { mutableStateOf(clipAt(suggestedStart(request.lines, request.initialPositionMs), duration)) }
    val arabic = rememberArabic(request)
    val audio by produceState<Result<ClipAudio?>?>(null) {
        value = runCatching { LyricsVideoExporter.audioFor(context, request.song) }
    }

    var making by remember { mutableStateOf<Job?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var made by remember { mutableStateOf<File?>(null) }
    var saved by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    // A video already made is of what was chosen then, not of what is chosen now.
    LaunchedEffect(look, clip) {
        made = null
        saved = false
        problem = null
    }

    val drawn = look.copy(translated = arabic.on && arabic.lines != null)
    val timed = remember(request, duration) { request.copy(durationMs = duration) }
    var preview by remember { mutableStateOf<LyricsVideoPainter?>(null) }
    var photoLost by remember { mutableStateOf(false) }
    LaunchedEffect(drawn) {
        val painter = LyricsVideoPainter.prepare(context, timed, arabic.lines, drawn, PREVIEW_WIDTH)
        if (painter == null) {
            look = look.copy(photo = null)
            photoLost = true
        } else {
            preview = painter
        }
    }

    val pickPhoto = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) {
            look = look.copy(photo = uri.toString())
            photoLost = false
        }
    }

    fun make() {
        problem = null
        progress = 0f
        making = scope.launch {
            try {
                val painter = LyricsVideoPainter.prepare(context, timed, arabic.lines, drawn) ?: return@launch
                made = LyricsVideoExporter.export(context, painter, clip, audio?.getOrNull()) { progress = it }
            } catch (e: CancellationException) {
                throw e
            } catch (e: NoRoomException) {
                problem = context.getString(R.string.lyrics_video_insufficient_storage, LyricsVideoExporter.NEEDED_MB, e.freeMb)
            } catch (_: ClipAudioException) {
                problem = context.getString(R.string.lyrics_video_audio_unavailable)
            } catch (_: Exception) {
                problem = context.getString(R.string.lyrics_video_export_failed)
            } finally {
                making = null
            }
        }
    }

    val busy = making != null
    AppSheet(onDismiss, title = stringResource(R.string.export_lyrics_video)) {
        Preview(preview, look.shape, clip, Modifier.align(Alignment.CenterHorizontally))
        Column(
            Modifier.padding(horizontal = 24.dp).padding(top = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (duration > CLIP_MAX_MS) {
                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(stringResource(R.string.lyrics_video_segment_label), style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${clock(clip.startMs)} – ${clock(clip.endMs)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Slider(
                        value = clip.startMs.toFloat(),
                        onValueChange = { clip = clipAt(it.toLong(), duration) },
                        valueRange = 0f..(duration - CLIP_MAX_MS).toFloat(),
                        enabled = !busy,
                    )
                }
            }
            ChoiceBar(
                ClipShape.entries.map { it.label },
                look.shape.ordinal,
                onSelect = { if (!busy) look = look.copy(shape = ClipShape.entries[it]) },
            )
            ChoiceBar(
                listOf(stringResource(R.string.lyrics_video_bg_cover), stringResource(R.string.lyrics_video_bg_photo)),
                if (look.photo == null) 0 else 1,
                onSelect = {
                    when {
                        busy -> Unit
                        it == 0 -> look = look.copy(photo = null)
                        else -> pickPhoto.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                    }
                },
            )
        }
        if (arabic.offered) {
            SheetRow(
                stringResource(R.string.lyrics_video_arabic_translation),
                onClick = { arabic.toggle() },
                enabled = !busy && !arabic.loading,
                description = when {
                    arabic.loading -> stringResource(R.string.lyrics_video_translating)
                    arabic.failed -> stringResource(R.string.lyrics_video_translation_unavailable)
                    else -> null
                },
                trailing = { Switch(checked = arabic.on, onCheckedChange = null, enabled = !busy && !arabic.loading) },
            )
        }
        SheetRow(
            stringResource(R.string.lyrics_video_watermark),
            onClick = { look = look.copy(signed = !look.signed) },
            enabled = !busy,
            trailing = { Switch(checked = look.signed, onCheckedChange = null, enabled = !busy) },
        )
        Column(
            Modifier.padding(horizontal = 24.dp).padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val silent = audio?.let { it.getOrNull() == null } == true
            val note = when {
                problem != null -> problem
                photoLost -> stringResource(R.string.lyrics_video_media_load_failed)
                silent -> stringResource(R.string.lyrics_video_audio_unavailable)
                else -> null
            }
            if (note != null) {
                Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            val video = made
            when {
                busy -> {
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.lyrics_video_rendering), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { making?.cancel() }) { Text(stringResource(R.string.cancel)) }
                    }
                }
                video != null -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                saved = LyricsVideoExporter.save(context, video, request.song.title)
                                if (!saved) problem = context.getString(R.string.lyrics_video_export_failed)
                            }
                        },
                        enabled = !saved,
                        modifier = Modifier.weight(1f),
                    ) { Text(stringResource(if (saved) R.string.saved_bang else R.string.save_to_device)) }
                    Button(
                        onClick = { context.startActivity(Intent.createChooser(LyricsVideoExporter.shareIntent(context, video), null)) },
                        modifier = Modifier.weight(1f),
                    ) { Text(stringResource(R.string.share)) }
                }
                else -> Button(
                    onClick = ::make,
                    enabled = audio != null && preview != null && !arabic.loading,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.export_lyrics_video)) }
            }
        }
    }
}

/** The clip, playing over and over, without its sound. */
@Composable
private fun Preview(painter: LyricsVideoPainter?, shape: ClipShape, clip: Clip, modifier: Modifier) {
    var elapsed by remember { mutableLongStateOf(0L) }
    LaunchedEffect(clip) {
        val started = withFrameMillis { it }
        while (true) withFrameMillis { elapsed = (it - started) % clip.lengthMs }
    }
    Box(
        modifier
            .height(PREVIEW_HEIGHT.dp)
            .aspectRatio(shape.width.toFloat() / shape.height)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (painter == null) {
            CircularProgressIndicator()
        } else {
            Canvas(Modifier.fillMaxSize()) {
                val scale = maxOf(size.width / painter.width, size.height / painter.height)
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.withScale(scale, scale) { painter.draw(this, clip.startMs + elapsed) }
                }
            }
        }
    }
}

/** The Arabic under each line: the player's own when it is showing that, fetched when it is first asked for. */
private class ArabicWords(
    val offered: Boolean,
    val lines: List<LyricLine>?,
    val on: Boolean,
    val loading: Boolean,
    val failed: Boolean,
    val toggle: () -> Unit,
)

@Composable
private fun rememberArabic(request: LyricsVideoExportRequest): ArabicWords {
    val scope = rememberCoroutineScope()
    val offered = remember(request) { request.lines.none { hasArabic(it.text) } }
    var lines by remember { mutableStateOf(request.translatedLines?.takeIf { found -> found.any { hasArabic(it.text) } }) }
    var on by remember { mutableStateOf(lines != null) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    return ArabicWords(offered, lines, on, loading, failed) {
        when {
            on -> on = false
            lines != null -> on = true
            else -> scope.launch {
                loading = true
                val found = LyricsTranslation.translate(request.song.videoId, request.lines, "ar")
                lines = (found as? LyricsTranslation.Result.Translated)?.lines
                on = lines != null
                failed = lines == null
                loading = false
            }
        }
    }
}

private fun clock(ms: Long): String = String.format(Locale.US, "%d:%02d", ms / 60_000, ms / 1_000 % 60)

private const val PREVIEW_WIDTH = 540
private const val PREVIEW_HEIGHT = 300
