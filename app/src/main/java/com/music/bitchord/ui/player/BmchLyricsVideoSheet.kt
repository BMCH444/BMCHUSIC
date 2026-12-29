package com.music.bitchord.ui.player

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RectF
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.ui.components.PillSegmentedControl
import com.music.bitchord.R
import com.music.bitchord.data.lyrics.LyricsTranslation
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.rememberIsForeground
import com.music.bitchord.ui.share.ShareAction
import dev.chrisbanes.haze.HazeState
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val VIDEO_CARD_SHAPE = RoundedCornerShape(16.dp)

/**
 * Studio sheet for configuring, previewing, rendering, saving, and sharing a
 * BMCH Lyrics Video clip (9:16 or 1:1) with album artwork or custom background.
 */
@Composable
internal fun BmchLyricsVideoSheet(
    hazeState: HazeState,
    request: LyricsVideoExportRequest,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()

    val lyricsBlur by AppSettings.lyricsBlur.collectAsStateWithLifecycle()
    val animatedBackdrop by AppSettings.effectiveAnimatedLyricsBackdrop.collectAsStateWithLifecycle()

    val syncedLines = remember(request.lines) {
        request.lines.filter { !it.isGap && it.text.isNotBlank() }
    }
    // Never stretch short <30s songs artificially to 30 seconds.
    val effectiveDurationMs = remember(request.durationMs, request.lines) {
        val lastStamp = request.lines.maxOfOrNull { maxOf(it.timeMs, it.endMs) } ?: 0L
        val computed = maxOf(
            request.durationMs,
            if (lastStamp > 0L) lastStamp + 2_500L else 0L,
        )
        computed.coerceAtLeast(if (request.durationMs > 0L) request.durationMs else LYRICS_VIDEO_CLIP_MIN_MS)
    }

    var segmentStartMs by remember(request.song.videoId) {
        mutableLongStateOf(
            suggestedLyricsVideoStartMs(
                lines = request.lines,
                currentPositionMs = request.initialPositionMs,
                trackDurationMs = effectiveDurationMs,
            ),
        )
    }
    val segment = remember(segmentStartMs, effectiveDurationMs) {
        clampLyricsVideoSegment(segmentStartMs, effectiveDurationMs)
    }
    val maxStartMs = remember(effectiveDurationMs) {
        (effectiveDurationMs - LYRICS_VIDEO_CLIP_MAX_MS).coerceAtLeast(0L)
    }

    var resolution by remember { mutableStateOf(LyricsVideoResolution.FHD_1080) }
    var aspectRatio by remember { mutableStateOf(LyricsVideoAspectRatio.PORTRAIT_9_16) }
    var frameRate by remember { mutableStateOf(LyricsVideoFrameRate.FPS_30) }
    var backgroundMode by remember { mutableStateOf(LyricsVideoBackgroundMode.ANIMATED_COVER) }
    var customMediaUri by remember { mutableStateOf<String?>(null) }
    var customPreviewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var mediaLoadFailed by remember { mutableStateOf(false) }
    var solidColorArgb by remember { mutableIntStateOf(SOLID_COLOR_PRESETS.first()) }
    var backgroundBlur by remember { mutableFloatStateOf(0.35f) }
    var backgroundDim by remember { mutableFloatStateOf(0.40f) }
    var lyricFontScale by remember { mutableFloatStateOf(1.0f) }

    val supports60Fps by remember(resolution, aspectRatio) {
        mutableStateOf(BmchLyricsVideoExporter.supports60FpsExport(resolution, aspectRatio))
    }
    LaunchedEffect(supports60Fps) {
        if (!supports60Fps && frameRate == LyricsVideoFrameRate.FPS_60) {
            frameRate = LyricsVideoFrameRate.FPS_30
        }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            backgroundMode = LyricsVideoBackgroundMode.GALLERY_IMAGE
            customMediaUri = uri.toString()
            mediaLoadFailed = false
        }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            backgroundMode = LyricsVideoBackgroundMode.GALLERY_VIDEO
            customMediaUri = uri.toString()
            mediaLoadFailed = false
        }
    }

    LaunchedEffect(backgroundMode, customMediaUri) {
        val uri = customMediaUri
        if (uri == null ||
            (backgroundMode != LyricsVideoBackgroundMode.GALLERY_IMAGE &&
                backgroundMode != LyricsVideoBackgroundMode.GALLERY_VIDEO)
        ) {
            customPreviewBitmap = null
            mediaLoadFailed = false
            return@LaunchedEffect
        }
        val loaded = if (backgroundMode == LyricsVideoBackgroundMode.GALLERY_IMAGE) {
            BmchLyricsVideoRenderer.loadGalleryBitmap(context, uri)
        } else {
            BmchLyricsVideoExporter.extractVideoPosterBitmap(context, uri)
        }
        customPreviewBitmap = loaded
        mediaLoadFailed = loaded == null
    }

    val initialArabic = remember(request.translatedLines) {
        request.translatedLines?.takeIf { lines -> lines.any { hasArabicScript(it.text) } }
    }
    val songAlreadyArabic = remember(request.lines) {
        request.lines.isNotEmpty() && request.lines.any { hasArabicScript(it.text) }
    }
    var arabicLines by remember(request.song.videoId) { mutableStateOf(initialArabic) }
    var includeArabic by remember(request.song.videoId) { mutableStateOf(initialArabic != null) }
    var translatingArabic by remember { mutableStateOf(false) }
    var translationUnavailableMsg by remember { mutableStateOf<String?>(null) }

    var includeWatermark by remember { mutableStateOf(true) }
    var includeAudio by remember { mutableStateOf(true) }
    var audioAvailable by remember(request.song.videoId) { mutableStateOf<Boolean?>(null) }

    LaunchedEffect(request.song.videoId) {
        audioAvailable = withContext(Dispatchers.IO) {
            BmchLyricsVideoExporter.resolveAuthorizedAudio(context, request.song) != null
        }
    }

    LaunchedEffect(includeArabic, request.song.videoId) {
        if (!includeArabic) {
            translationUnavailableMsg = null
            return@LaunchedEffect
        }
        if (songAlreadyArabic) {
            includeArabic = false
            translationUnavailableMsg = context.getString(R.string.lyrics_video_already_arabic)
            return@LaunchedEffect
        }
        if (arabicLines != null || request.lines.isEmpty()) return@LaunchedEffect
        translatingArabic = true
        translationUnavailableMsg = null
        val outcome = LyricsTranslation.translate(request.song.videoId, request.lines, "ar")
        translatingArabic = false
        when (outcome) {
            is LyricsTranslation.Result.Translated -> arabicLines = outcome.lines
            is LyricsTranslation.Result.SameLanguage -> {
                includeArabic = false
                translationUnavailableMsg = context.getString(R.string.lyrics_video_already_arabic)
            }
            LyricsTranslation.Result.Unavailable -> {
                includeArabic = false
                translationUnavailableMsg = context.getString(R.string.lyrics_video_translation_unavailable)
            }
        }
    }

    // Export lifecycle state.
    var exportJob by remember { mutableStateOf<Job?>(null) }
    var exporting by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableFloatStateOf(0f) }
    var exportedFile by remember { mutableStateOf<File?>(null) }
    var exportError by remember { mutableStateOf<LyricsVideoExportError?>(null) }
    var savingGallery by remember { mutableStateOf(false) }
    var savedToGallery by remember { mutableStateOf(false) }

    // Any parameter change invalidates an older finished render.
    LaunchedEffect(
        segment.startMs,
        segment.endMs,
        resolution,
        aspectRatio,
        frameRate,
        backgroundMode,
        customMediaUri,
        solidColorArgb,
        backgroundBlur,
        backgroundDim,
        lyricFontScale,
        includeArabic,
        includeWatermark,
        includeAudio,
        request.lyricsOffsetMs,
    ) {
        if (!exporting) {
            exportedFile = null
            savedToGallery = false
            exportError = null
        }
    }

    val cancelOrDismiss: () -> Unit = {
        if (exporting) {
            exportJob?.cancel()
            exportJob = null
            exporting = false
            exportError = LyricsVideoExportError.Cancelled
        } else {
            onDismiss()
        }
    }
    BackHandler(onBack = cancelOrDismiss)

    var previewPlaying by remember { mutableStateOf(true) }
    val needsSelectedMedia = (backgroundMode == LyricsVideoBackgroundMode.GALLERY_IMAGE ||
        backgroundMode == LyricsVideoBackgroundMode.GALLERY_VIDEO) &&
        (customMediaUri.isNullOrBlank() || mediaLoadFailed)

    PlayerDrawer(
        hazeState = hazeState,
        title = stringResource(R.string.export_lyrics_video),
        onDismiss = cancelOrDismiss,
        modifier = modifier,
        titleGap = 6.dp,
        maxHeight = (LocalConfiguration.current.screenHeightDp * 0.92f).dp,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (request.lines.isEmpty()) {
                ErrorBanner(stringResource(R.string.lyrics_video_missing_lyrics))
                return@Column
            }

            // Isolated live WYSIWYG preview composable (never recomposes parent sliders/toggles).
            LyricsVideoPreviewSection(
                context = context,
                request = request,
                arabicLines = arabicLines,
                includeArabic = includeArabic && arabicLines != null,
                includeWatermark = includeWatermark,
                lyricsBlur = lyricsBlur,
                animatedBackdrop = animatedBackdrop,
                aspectRatio = aspectRatio,
                resolution = resolution,
                frameRate = frameRate,
                backgroundMode = backgroundMode,
                customMediaUri = customMediaUri,
                customPreviewBitmap = customPreviewBitmap,
                solidColorArgb = solidColorArgb,
                backgroundBlur = backgroundBlur,
                backgroundDim = backgroundDim,
                lyricFontScale = lyricFontScale,
                segment = segment,
                previewPlaying = previewPlaying && !exporting,
                onTogglePlay = { if (!exporting) previewPlaying = !previewPlaying },
            )

            // 30-second segment selector (forced LTR timeline so scrubbers never invert in Arabic).
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(VIDEO_CARD_SHAPE)
                    .background(Color.White.copy(alpha = 0.06f))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.lyrics_video_segment_label),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        modifier = Modifier.weight(1f),
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(
                            text = "${formatClipClock(segment.startMs)} – ${formatClipClock(segment.endMs)} (${(segment.durationMs / 1000L)}s)",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.72f),
                        )
                    }
                }

                if (maxStartMs > 0L) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Slider(
                            value = segment.startMs.toFloat(),
                            onValueChange = { if (!exporting) segmentStartMs = it.roundToInt().toLong() },
                            valueRange = 0f..maxStartMs.toFloat(),
                            enabled = !exporting,
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = Color.White,
                                inactiveTrackColor = Color.White.copy(alpha = 0.2f),
                            ),
                        )
                    }
                }

                val quickLines = remember(syncedLines) {
                    syncedLines.filterIndexed { i, _ -> i % 2 == 0 || syncedLines.size <= 16 }.take(24)
                }
                if (quickLines.isNotEmpty() && maxStartMs > 0L) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        quickLines.forEach { line ->
                            val isSelected = line.timeMs in segment.startMs..segment.endMs
                            Text(
                                text = line.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = if (isSelected) 1f else 0.72f),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = if (isSelected) 0.22f else 0.08f))
                                    .clickable(enabled = !exporting) {
                                        haptics.play(Haptic.Tap)
                                        segmentStartMs = clampLyricsVideoSegment(
                                            requestedStartMs = (line.timeMs - 500L).coerceAtLeast(0L),
                                            trackDurationMs = effectiveDurationMs,
                                        ).startMs
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }

            // Optional Background Style card (Cover, Custom Photo, Custom Video, Solid Color).
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(VIDEO_CARD_SHAPE)
                    .background(Color.White.copy(alpha = 0.06f))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.lyrics_video_background),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.75f),
                )
                PillSegmentedControl(
                    options = listOf(
                        stringResource(R.string.lyrics_video_bg_cover),
                        stringResource(R.string.lyrics_video_bg_photo),
                        stringResource(R.string.lyrics_video_bg_video),
                        stringResource(R.string.lyrics_video_bg_color),
                    ),
                    selectedIndex = LyricsVideoBackgroundMode.entries.indexOf(backgroundMode),
                    enabled = !exporting,
                    onSelect = { idx ->
                        val picked = LyricsVideoBackgroundMode.entries[idx]
                        backgroundMode = picked
                        when (picked) {
                            LyricsVideoBackgroundMode.GALLERY_IMAGE -> if (customMediaUri == null) {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                            LyricsVideoBackgroundMode.GALLERY_VIDEO -> if (customMediaUri == null) {
                                videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                            }
                            else -> Unit
                        }
                    },
                )

                if (backgroundMode == LyricsVideoBackgroundMode.GALLERY_IMAGE ||
                    backgroundMode == LyricsVideoBackgroundMode.GALLERY_VIDEO
                ) {
                    val isVideo = backgroundMode == LyricsVideoBackgroundMode.GALLERY_VIDEO
                    FilledTonalButton(
                        onClick = {
                            if (isVideo) {
                                videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                            } else {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }
                        },
                        enabled = !exporting,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = if (isVideo) Icons.Rounded.Videocam else Icons.Rounded.Image,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (customMediaUri != null) {
                                stringResource(R.string.lyrics_video_change_media)
                            } else if (isVideo) {
                                stringResource(R.string.lyrics_video_pick_video)
                            } else {
                                stringResource(R.string.lyrics_video_pick_photo)
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (mediaLoadFailed) {
                        Text(
                            text = stringResource(R.string.lyrics_video_media_load_failed),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFFFB4B4),
                        )
                    }
                }

                if (backgroundMode == LyricsVideoBackgroundMode.SOLID_COLOR) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SOLID_COLOR_PRESETS.forEach { argb ->
                            val selected = solidColorArgb == argb
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) Color.White else Color.White.copy(alpha = 0.28f),
                                        shape = CircleShape,
                                    )
                                    .clickable(enabled = !exporting) {
                                        haptics.play(Haptic.Tap)
                                        solidColorArgb = argb
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                if (backgroundMode == LyricsVideoBackgroundMode.GALLERY_IMAGE ||
                    backgroundMode == LyricsVideoBackgroundMode.GALLERY_VIDEO
                ) {
                    SliderLabelRow(
                        label = stringResource(R.string.lyrics_video_blur),
                        valueText = "${(backgroundBlur * 100f).roundToInt()}%",
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Slider(
                            value = backgroundBlur,
                            onValueChange = { if (!exporting) backgroundBlur = it.coerceIn(0f, 1f) },
                            valueRange = 0f..1f,
                            enabled = !exporting,
                            colors = sliderColors(),
                        )
                    }
                }

                if (backgroundMode != LyricsVideoBackgroundMode.ANIMATED_COVER) {
                    SliderLabelRow(
                        label = stringResource(R.string.lyrics_video_dim),
                        valueText = "${(backgroundDim * 100f).roundToInt()}%",
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Slider(
                            value = backgroundDim,
                            onValueChange = { if (!exporting) backgroundDim = it.coerceIn(0f, 0.85f) },
                            valueRange = 0f..0.85f,
                            enabled = !exporting,
                            colors = sliderColors(),
                        )
                    }
                }

                SliderLabelRow(
                    label = stringResource(R.string.lyrics_video_font_scale),
                    valueText = String.format(Locale.US, "%.2fx", lyricFontScale),
                )
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Slider(
                        value = lyricFontScale,
                        onValueChange = { if (!exporting) lyricFontScale = it.coerceIn(0.8f, 1.3f) },
                        valueRange = 0.8f..1.3f,
                        enabled = !exporting,
                        colors = sliderColors(),
                    )
                }
            }

            // Export options card: Translation, Watermark, Audio, Aspect Ratio, Resolution, FPS.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(VIDEO_CARD_SHAPE)
                    .background(Color.White.copy(alpha = 0.06f))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OptionSwitchRow(
                    title = stringResource(R.string.lyrics_video_arabic_translation),
                    subtitle = when {
                        translatingArabic -> stringResource(R.string.lyrics_video_translating)
                        translationUnavailableMsg != null -> translationUnavailableMsg
                        else -> null
                    },
                    checked = includeArabic,
                    enabled = !exporting && !translatingArabic && !songAlreadyArabic,
                    onCheckedChange = { includeArabic = it },
                )
                OptionSwitchRow(
                    title = stringResource(R.string.lyrics_video_watermark),
                    checked = includeWatermark,
                    enabled = !exporting,
                    onCheckedChange = { includeWatermark = it },
                )
                OptionSwitchRow(
                    title = stringResource(R.string.lyrics_video_include_audio),
                    subtitle = if (audioAvailable == false) {
                        stringResource(R.string.lyrics_video_audio_unavailable)
                    } else {
                        null
                    },
                    checked = includeAudio,
                    enabled = !exporting,
                    onCheckedChange = { includeAudio = it },
                )

                Text(
                    text = stringResource(R.string.lyrics_video_aspect_ratio),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.75f),
                )
                PillSegmentedControl(
                    options = listOf(
                        stringResource(R.string.lyrics_video_ratio_portrait),
                        stringResource(R.string.lyrics_video_ratio_square),
                    ),
                    selectedIndex = LyricsVideoAspectRatio.entries.indexOf(aspectRatio),
                    enabled = !exporting,
                    onSelect = { aspectRatio = LyricsVideoAspectRatio.entries[it] },
                )

                Text(
                    text = stringResource(R.string.lyrics_video_resolution),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.75f),
                )
                PillSegmentedControl(
                    options = LyricsVideoResolution.entries.map { it.label },
                    selectedIndex = LyricsVideoResolution.entries.indexOf(resolution),
                    enabled = !exporting,
                    onSelect = { resolution = LyricsVideoResolution.entries[it] },
                )

                Text(
                    text = if (supports60Fps) {
                        stringResource(R.string.lyrics_video_fps)
                    } else {
                        "${stringResource(R.string.lyrics_video_fps)} · ${stringResource(R.string.lyrics_video_60fps_unsupported)}"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.75f),
                )
                PillSegmentedControl(
                    options = listOf(
                        stringResource(R.string.lyrics_video_30fps),
                        stringResource(R.string.lyrics_video_60fps),
                    ),
                    selectedIndex = if (frameRate == LyricsVideoFrameRate.FPS_60 && supports60Fps) 1 else 0,
                    enabled = !exporting,
                    disabled = if (supports60Fps) emptySet() else setOf(1),
                    onSelect = { idx ->
                        frameRate = if (idx == 1 && supports60Fps) {
                            LyricsVideoFrameRate.FPS_60
                        } else {
                            LyricsVideoFrameRate.FPS_30
                        }
                    },
                )
            }

            exportError?.let { err ->
                ErrorBanner(
                    when (err) {
                        LyricsVideoExportError.MissingLyrics -> stringResource(R.string.lyrics_video_missing_lyrics)
                        LyricsVideoExportError.TooShort -> stringResource(R.string.lyrics_video_export_too_short)
                        LyricsVideoExportError.NoMediaSelected -> stringResource(R.string.lyrics_video_no_media_selected)
                        LyricsVideoExportError.MediaLoadFailed -> stringResource(R.string.lyrics_video_media_load_failed)
                        is LyricsVideoExportError.InsufficientStorage -> stringResource(
                            R.string.lyrics_video_insufficient_storage,
                            err.requiredMb,
                            err.availableMb,
                        )
                        LyricsVideoExportError.AudioUnavailable -> stringResource(R.string.lyrics_video_audio_unavailable)
                        LyricsVideoExportError.Cancelled -> stringResource(R.string.lyrics_video_export_cancelled)
                        is LyricsVideoExportError.Failed -> stringResource(R.string.lyrics_video_export_failed)
                    },
                )
            }

            val readyFile = exportedFile
            if (exporting) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.lyrics_video_rendering),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                        )
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = "${(exportProgress * 100f).roundToInt().coerceIn(0, 100)}%",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White,
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = { exportProgress.coerceIn(0f, 1f) },
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.2f),
                        strokeCap = StrokeCap.Round,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp),
                    )
                    ShareAction(
                        label = stringResource(R.string.cancel),
                        icon = Icons.Rounded.Close,
                        accent = false,
                        enabled = true,
                        plainFill = Color.White.copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth(),
                        onClick = cancelOrDismiss,
                    )
                }
            } else if (readyFile != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ShareAction(
                        label = stringResource(R.string.save_to_device),
                        icon = Icons.Rounded.Download,
                        accent = false,
                        enabled = !savingGallery,
                        saved = savedToGallery,
                        savedLabel = stringResource(R.string.saved_bang),
                        plainFill = Color.White.copy(alpha = 0.12f),
                        busy = savingGallery,
                        busyLabel = stringResource(R.string.lyrics_share_saving),
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptics.play(Haptic.Tap)
                            savingGallery = true
                            scope.launch {
                                val ok = BmchLyricsVideoExporter.saveToGallery(
                                    context = context,
                                    video = readyFile,
                                    songTitle = request.song.title,
                                )
                                savingGallery = false
                                savedToGallery = ok
                                if (!ok) {
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.lyrics_video_export_failed),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            }
                        },
                    )
                    ShareAction(
                        label = stringResource(R.string.share),
                        icon = Icons.Rounded.IosShare,
                        accent = true,
                        enabled = !savingGallery,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            haptics.play(Haptic.Tap)
                            val intent = shareVideoIntent(context, readyFile)
                            if (intent != null) {
                                context.startActivity(
                                    Intent.createChooser(intent, context.getString(R.string.export_lyrics_video)),
                                )
                            } else {
                                Toast.makeText(
                                    context,
                                    context.getString(R.string.lyrics_video_export_failed),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                    )
                }
                ShareAction(
                    label = stringResource(R.string.lyrics_video_reexport),
                    icon = Icons.Rounded.Refresh,
                    accent = false,
                    enabled = !savingGallery,
                    plainFill = Color.White.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        exportedFile = null
                        savedToGallery = false
                    },
                )
            } else {
                ShareAction(
                    label = stringResource(R.string.export_lyrics_video_action),
                    icon = Icons.Rounded.Movie,
                    accent = true,
                    enabled = !translatingArabic && !needsSelectedMedia,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        haptics.play(Haptic.Select)
                        exportError = null
                        exportedFile = null
                        savedToGallery = false
                        exportProgress = 0f
                        exporting = true
                        val resolvedRequest = request.copy(
                            translatedLines = arabicLines ?: request.translatedLines,
                        )
                        val exportConfig = LyricsVideoExportConfig(
                            resolution = resolution,
                            frameRate = frameRate,
                            aspectRatio = aspectRatio,
                            backgroundMode = backgroundMode,
                            customMediaUri = customMediaUri,
                            solidColorArgb = solidColorArgb,
                            backgroundBlur = backgroundBlur,
                            backgroundDim = backgroundDim,
                            lyricFontScale = lyricFontScale,
                            includeTranslation = includeArabic && arabicLines != null,
                            includeWatermark = includeWatermark,
                            includeAudio = includeAudio,
                            blurUnfocusedLines = lyricsBlur,
                            animatedBackdrop = animatedBackdrop,
                        )
                        exportJob = scope.launch {
                            val outcome = BmchLyricsVideoExporter.export(
                                context = context,
                                request = resolvedRequest,
                                segment = segment,
                                config = exportConfig,
                                onProgress = { p -> exportProgress = p },
                            )
                            exporting = false
                            exportJob = null
                            when (outcome) {
                                is LyricsVideoExportOutcome.Success -> exportedFile = outcome.file
                                is LyricsVideoExportOutcome.Error -> exportError = outcome.reason
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun LyricsVideoPreviewSection(
    context: android.content.Context,
    request: LyricsVideoExportRequest,
    arabicLines: List<com.music.bitchord.data.lyrics.LyricLine>?,
    includeArabic: Boolean,
    includeWatermark: Boolean,
    lyricsBlur: Boolean,
    animatedBackdrop: Boolean,
    aspectRatio: LyricsVideoAspectRatio,
    resolution: LyricsVideoResolution,
    frameRate: LyricsVideoFrameRate,
    backgroundMode: LyricsVideoBackgroundMode,
    customMediaUri: String?,
    customPreviewBitmap: Bitmap?,
    solidColorArgb: Int,
    backgroundBlur: Float,
    backgroundDim: Float,
    lyricFontScale: Float,
    segment: LyricsVideoSegment,
    previewPlaying: Boolean,
    onTogglePlay: () -> Unit,
) {
    val foreground = rememberIsForeground()
    val previewW = 540
    val previewH = if (aspectRatio == LyricsVideoAspectRatio.SQUARE_1_1) 540 else 960
    val previewBitmap = remember(aspectRatio) {
        Bitmap.createBitmap(previewW, previewH, Bitmap.Config.ARGB_8888)
    }
    val previewCanvas = remember(previewBitmap) { android.graphics.Canvas(previewBitmap) }
    val previewPaint = remember { Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG) }
    var previewRenderer by remember { mutableStateOf<BmchLyricsVideoRenderer?>(null) }

    LaunchedEffect(
        request.song.videoId,
        request.artworkUrl,
        request.durationMs,
        request.lines,
        arabicLines,
        includeArabic,
        includeWatermark,
        lyricsBlur,
        animatedBackdrop,
        request.lyricsOffsetMs,
        aspectRatio,
        backgroundMode,
        customMediaUri,
        customPreviewBitmap,
        solidColorArgb,
        backgroundBlur,
        backgroundDim,
        lyricFontScale,
    ) {
        val next = BmchLyricsVideoRenderer.prepare(
            context = context,
            spec = BmchLyricsVideoRenderSpec(
                song = request.song,
                artworkUrl = request.artworkUrl,
                durationMs = request.durationMs.coerceAtLeast(segment.endMs),
                lines = request.lines,
                translatedLines = arabicLines,
                showTranslation = includeArabic,
                showWatermark = includeWatermark,
                blurUnfocusedLines = lyricsBlur,
                animatedBackdrop = animatedBackdrop,
                lyricsOffsetMs = request.lyricsOffsetMs,
                width = previewW,
                height = previewH,
                backgroundMode = backgroundMode,
                customMediaUri = customMediaUri,
                customPreviewBitmap = customPreviewBitmap,
                solidColorArgb = solidColorArgb,
                backgroundBlur = backgroundBlur,
                backgroundDim = backgroundDim,
                lyricFontScale = lyricFontScale,
                drawBackground = true,
            ),
        )
        val old = previewRenderer
        previewRenderer = next
        old?.dispose()
    }

    DisposableEffect(previewBitmap) {
        onDispose {
            previewRenderer?.dispose()
            previewRenderer = null
            if (!previewBitmap.isRecycled) previewBitmap.recycle()
        }
    }

    var previewTick by remember { mutableLongStateOf(0L) }
    var clockSec by remember(segment.startMs, segment.durationMs) { mutableIntStateOf(0) }

    // Draw initial frame whenever renderer or segment bounds change (zero double draw).
    LaunchedEffect(previewRenderer, segment.startMs, aspectRatio) {
        val r = previewRenderer ?: return@LaunchedEffect
        if (!previewBitmap.isRecycled) {
            r.drawFrame(previewCanvas, clockSec * 1_000L, segment.startMs)
            previewTick++
        }
    }

    // Advance live preview inside isolated frame loop, paused automatically in background.
    LaunchedEffect(
        previewRenderer,
        segment.startMs,
        segment.durationMs,
        previewPlaying,
        foreground,
        frameRate,
        aspectRatio,
    ) {
        val r = previewRenderer ?: return@LaunchedEffect
        if (!previewPlaying || !foreground || request.lines.isEmpty()) return@LaunchedEffect
        val clipLen = segment.durationMs.coerceAtLeast(1_000L)
        val minStepMs = (1_000L / frameRate.fps).coerceAtLeast(16L)
        var elapsedMs = (clockSec * 1_000L) % clipLen
        var lastFrameMs = -1L
        var lastDrawMs = 0L
        while (isActive) {
            withFrameMillis { now ->
                if (lastFrameMs >= 0L) {
                    val delta = (now - lastFrameMs).coerceIn(0L, 66L)
                    elapsedMs = (elapsedMs + delta) % clipLen
                    val sec = (elapsedMs / 1_000L).toInt()
                    if (sec != clockSec) clockSec = sec
                }
                lastFrameMs = now
                if (now - lastDrawMs >= minStepMs && !previewBitmap.isRecycled) {
                    r.drawFrame(previewCanvas, elapsedMs, segment.startMs)
                    previewTick++
                    lastDrawMs = now
                }
            }
        }
    }

    val previewBoxH = (LocalConfiguration.current.screenHeightDp * 0.34f).dp.coerceIn(200.dp, 310.dp)
    val boxRatio = if (aspectRatio == LyricsVideoAspectRatio.SQUARE_1_1) 1f else 9f / 16f
    Box(
        modifier = Modifier
            .height(previewBoxH)
            .aspectRatio(boxRatio)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.Black)
            .border(0.75.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(18.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onTogglePlay,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val tick = previewTick
            if (tick >= 0L && !previewBitmap.isRecycled) {
                val rect = RectF(0f, 0f, size.width, size.height)
                drawContext.canvas.nativeCanvas.drawBitmap(previewBitmap, null, rect, previewPaint)
            }
        }
        if (previewRenderer == null) {
            CircularProgressIndicator(
                color = Color.White.copy(alpha = 0.7f),
                strokeWidth = 2.dp,
                modifier = Modifier.size(28.dp),
            )
        } else if (!previewPlaying) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(26.dp),
                )
            }
        }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = "${formatClipClock(clockSec * 1_000L)} / ${formatClipClock(segment.durationMs)} · ${aspectRatio.labelRatio} · ${resolution.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.9f),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SliderLabelRow(label: String, valueText: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.8f),
        )
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = Color.White.copy(alpha = 0.8f),
            )
        }
    }
}

@Composable
private fun sliderColors() = SliderDefaults.colors(
    thumbColor = Color.White,
    activeTrackColor = Color.White,
    inactiveTrackColor = Color.White.copy(alpha = 0.2f),
)

@Composable
private fun OptionSwitchRow(
    title: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = if (enabled) 0.95f else 0.45f),
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.65f),
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        IosSwitch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = { if (enabled) onCheckedChange(it) },
        )
    }
}

@Composable
private fun ErrorBanner(message: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(VIDEO_CARD_SHAPE)
            .background(Color(0x33FF5252))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFFFFB4B4),
        )
    }
}

private fun formatClipClock(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1_000L).toInt()
    val min = totalSec / 60
    val sec = totalSec % 60
    return String.format(Locale.US, "%d:%02d", min, sec)
}
