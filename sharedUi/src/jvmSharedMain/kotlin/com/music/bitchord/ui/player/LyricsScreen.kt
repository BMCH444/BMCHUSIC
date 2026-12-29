package com.music.bitchord.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.LongState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.lyrics.LyricAlignment
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.isGeniusSectionHeader
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.close_lyrics
import com.music.bitchord.sharedui.resources.lyrics_by
import com.music.bitchord.sharedui.resources.lyrics_options
import com.music.bitchord.sharedui.resources.lyrics_saved_with_download
import com.music.bitchord.sharedui.resources.no_lyrics_for_track
import com.music.bitchord.sharedui.resources.pause
import com.music.bitchord.sharedui.resources.play
import com.music.bitchord.sharedui.resources.translate
import com.music.bitchord.ui.components.faded
import com.music.bitchord.ui.components.fadedLayer
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.icons.AppIcons
import com.music.bitchord.ui.theme.Dusk
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** The words, following the voice, on night blue. */
@Composable
internal fun LyricsPage(
    state: NowPlaying,
    position: PlaybackPosition,
    lyrics: PlayerLyrics,
    actions: PlayerActions,
    onBack: () -> Unit,
) {
    val song = state.song
    val extrasUi = rememberLyricExtras(song.videoId, lyrics.lines)
    var optionsOpen by remember { mutableStateOf(false) }
    KeepScreenOn(state.isPlaying)

    Surface(color = Dusk.Night, contentColor = Color.White, modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            LyricsTopBar(song.title, extrasUi, hasLyrics = !lyrics.lines.isNullOrEmpty(), onBack = onBack)
            Box(Modifier.weight(1f).widthIn(max = 720.dp).fillMaxWidth()) {
                val lines = lyrics.lines
                when {
                    !lines.isNullOrEmpty() -> LyricLines(state, position, lines, extrasUi.extras.lines, actions.seekTo)
                    lyrics.unavailable -> Text(
                        stringResource(Res.string.no_lyrics_for_track),
                        style = MaterialTheme.typography.titleMedium,
                        color = Dusk.NightMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.align(Alignment.Center).padding(32.dp),
                    )
                    else -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Dusk.NightMuted)
                }
            }
            Column(Modifier.widthIn(max = 560.dp).padding(horizontal = 28.dp)) {
                LyricsCaption(lyrics) { optionsOpen = true }
                SeekSection(state, position, actions, Color.White, middle = {
                    IconButton(onClick = actions.playPause) {
                        Icon(
                            if (state.isPlaying) AppIcons.Pause else AppIcons.Play,
                            stringResource(if (state.isPlaying) Res.string.pause else Res.string.play),
                            Modifier.size(30.dp),
                        )
                    }
                })
            }
        }
    }
    if (optionsOpen) {
        LyricsOptionsSheet(
            state = state,
            lyrics = lyrics,
            extrasUi = extrasUi,
            positionMs = { position.positionMs },
            actions = actions,
            onDismiss = { optionsOpen = false },
        )
    }
}

@Composable
private fun LyricsTopBar(title: String, extrasUi: LyricExtrasUi, hasLyrics: Boolean, onBack: () -> Unit) {
    val haptics = rememberHaptics()
    val on = extrasUi.extras.shown == LyricExtra.TRANSLATION
    val loading = extrasUi.extras.loading == LyricExtra.TRANSLATION
    Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.widthIn(min = PILL_WIDTH)) {
            IconButton(onClick = onBack) {
                Icon(AppIcons.ChevronDown, stringResource(Res.string.close_lyrics), Modifier.size(30.dp))
            }
        }
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = Dusk.Haze,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        )
        Box(Modifier.widthIn(min = PILL_WIDTH), contentAlignment = Alignment.CenterEnd) {
            if (hasLyrics) {
                Surface(
                    onClick = { haptics.play(Haptic.Tap); extrasUi.toggleTranslation() },
                    shape = CircleShape,
                    color = if (on) Dusk.Haze else Color.White.copy(alpha = 0.12f),
                    contentColor = if (on) Dusk.Night else Color.White,
                ) {
                    Row(
                        Modifier.heightIn(min = 34.dp).padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (loading) CircularProgressIndicator(Modifier.size(14.dp), color = Color.White, strokeWidth = 2.dp)
                        Text(stringResource(Res.string.translate), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            }
        }
    }
}

private val PILL_WIDTH = 76.dp

/** Whose words these are. It is also the way into everything that can be changed about them. */
@Composable
private fun LyricsCaption(lyrics: PlayerLyrics, onOpen: () -> Unit) {
    val text = when {
        lyrics.source != null -> stringResource(Res.string.lyrics_by, lyrics.source.label)
        !lyrics.lines.isNullOrEmpty() -> stringResource(Res.string.lyrics_saved_with_download)
        lyrics.unavailable -> null
        else -> return
    }
    Row(
        Modifier.clip(CircleShape).clickable(onClick = onOpen).heightIn(min = 40.dp).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(AppIcons.Sliders, contentDescription = stringResource(Res.string.lyrics_options), tint = Dusk.NightMuted, modifier = Modifier.size(18.dp))
        Text(
            text ?: stringResource(Res.string.lyrics_options),
            style = MaterialTheme.typography.labelMedium,
            color = Dusk.NightMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LyricLines(
    state: NowPlaying,
    position: PlaybackPosition,
    lines: List<LyricLine>,
    extraLines: List<LyricLine>?,
    seekTo: (Long) -> Unit,
) {
    val songId = state.song.videoId
    // Sources without timing stamp every line zero: words to read, not to follow.
    val timed = remember(lines) { lines.any { it.timeMs > 0 } }
    val playhead = rememberLyricPlayhead(position, songId)
    val clock = rememberLyricClock(lines, playhead, state.isPlaying && timed)
    val offsets by PlayerSettings.songLyricsOffsets.collectAsStateWithLifecycle()
    val sung by remember(lines, timed) { derivedStateOf { if (timed) activeLyricRows(lines, clock.longValue) else emptyList() } }
    val listState = rememberLazyListState()
    val dragged by listState.interactionSource.collectIsDraggedAsState()
    var browsing by remember(lines) { mutableStateOf(false) }
    val haptics = rememberHaptics()
    val reduceMotion by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()

    // The list follows the voice until a finger takes it, and again a while after it lets go.
    LaunchedEffect(dragged) {
        if (dragged) {
            browsing = true
        } else if (browsing) {
            delay(FOLLOW_AGAIN_MS)
            browsing = false
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val room = maxHeight
        val row = sung.lastOrNull() ?: 0
        var placed by remember(lines) { mutableStateOf(false) }
        LaunchedEffect(row, browsing, timed) {
            if (!timed || browsing) return@LaunchedEffect
            if (placed && !reduceMotion) listState.animateScrollToItem(row) else listState.scrollToItem(row)
            placed = true
        }
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = if (timed) room * 0.3f else 24.dp, bottom = if (timed) room * 0.6f else 48.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
            modifier = Modifier.fillMaxSize().fadingEdges(),
        ) {
            itemsIndexed(lines) { index, line ->
                LyricRow(
                    line = line,
                    extra = extraLines?.getOrNull(index)?.text?.takeIf { it.isNotBlank() && it != line.text },
                    sung = !timed || index in sung,
                    timed = timed,
                    clock = clock,
                    modifier = if (!timed) Modifier else Modifier.clickable(interactionSource = null, indication = null) {
                        haptics.play(Haptic.Tap)
                        browsing = false
                        seekTo(adjustedLyricsSeekTarget(line.timeMs, offsets[songId] ?: 0))
                    },
                )
            }
        }
    }
}

private const val FOLLOW_AGAIN_MS = 3_500L

@Composable
private fun LyricRow(line: LyricLine, extra: String?, sung: Boolean, timed: Boolean, clock: LongState, modifier: Modifier) {
    val header = !timed && isGeniusSectionHeader(line.text)
    // Laid out at one size and scaled, so a line lighting up never moves the ones around it.
    val scale by animateFloatAsState(if (sung && timed) 1f else RESTING_SCALE, label = "lyricScale")
    val lit = sung && !header
    val color by animateColorAsState(if (lit) Color.White else Dusk.NightMuted, label = "lyricColor")
    val fade by animateFloatAsState(if (lit) 1f else RESTING_ALPHA, label = "lyricFade")
    val rtl = remember(line.text) { isRtl(line.text) }
    val atEnd = line.alignment == LyricAlignment.End
    val align = if (atEnd) TextAlign.End else TextAlign.Start
    Column(
        modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(if (rtl != atEnd) 1f else 0f, 0.5f)
            },
    ) {
        val style = MaterialTheme.typography.headlineSmall.copy(
            fontSize = if (header) 16.sp else 25.sp,
            lineHeight = if (header) 24.sp else 36.sp,
            fontWeight = if (header) FontWeight.Medium else FontWeight.SemiBold,
            textAlign = align,
            textDirection = TextDirection.Content,
        )
        if (line.isGap) {
            Icon(AppIcons.MusicNote, contentDescription = null, tint = color, modifier = Modifier.faded(fade).size(26.dp).align(if (rtl != atEnd) Alignment.End else Alignment.Start))
        } else {
            SungText(line, sung && timed, clock, color, style, Modifier.faded(fade))
        }
        line.background?.takeIf { !it.isGap }?.let {
            SungText(it, sung && timed, clock, color, style.copy(fontSize = 18.sp, lineHeight = 27.sp), Modifier.faded(fade * 0.8f))
        }
        if (extra != null) {
            Text(
                extra,
                style = MaterialTheme.typography.bodyLarge.copy(textAlign = align, textDirection = TextDirection.Content),
                color = if (sung) Dusk.Haze else Dusk.NightMuted,
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp).faded(if (sung) 1f else RESTING_ALPHA),
            )
        }
    }
}

private const val RESTING_SCALE = 0.86f
private const val RESTING_ALPHA = 0.75f

/** How bright the words still to come are in the line being sung. */
private const val WAITING_ALPHA = 0.45f

/** A line that fills with light word by word where its timing goes that deep, and all at once where it does not. */
@Composable
private fun SungText(line: LyricLine, sung: Boolean, clock: LongState, color: Color, style: TextStyle, modifier: Modifier) {
    var layout by remember(line) { mutableStateOf<TextLayoutResult?>(null) }
    val sweeping = sung && line.isWordSynced
    Text(
        line.text,
        style = style,
        color = color,
        onTextLayout = { layout = it },
        modifier = modifier.fillMaxWidth().then(
            if (!sweeping) {
                Modifier
            } else {
                Modifier.drawWithContent {
                    val text = layout ?: return@drawWithContent drawContent()
                    fadedLayer(WAITING_ALPHA) { drawText(text, color = color) }
                    sungBoxes(text, line.revealedChars(clock.longValue)).forEach {
                        clipRect(it.left, it.top, it.right, it.bottom) { drawText(text, color = color) }
                    }
                }
            },
        ),
    )
}

/** One box per row of [text], covering its first [chars] letters from the side the row starts on. */
internal fun sungBoxes(text: TextLayoutResult, chars: Float): List<Rect> = buildList {
    val width = text.size.width.toFloat()
    for (row in 0 until text.lineCount) {
        val start = text.getLineStart(row)
        val end = text.getLineEnd(row, visibleEnd = true)
        if (chars <= start) break
        val top = text.getLineTop(row)
        val bottom = text.getLineBottom(row)
        if (chars >= end) {
            add(Rect(0f, top, width, bottom))
            continue
        }
        val whole = chars.toInt().coerceIn(start, end)
        val from = text.getHorizontalPosition(whole, usePrimaryDirection = true)
        val to = text.getHorizontalPosition((whole + 1).coerceAtMost(end), usePrimaryDirection = true)
        val edge = from + (to - from) * (chars - whole)
        add(
            if (text.getParagraphDirection(start) == ResolvedTextDirection.Rtl) Rect(edge, top, width, bottom)
            else Rect(0f, top, edge, bottom),
        )
    }
}

/** Whether more of [text] reads right to left than left to right. */
internal fun isRtl(text: String): Boolean = text.sumOf {
    when (Character.getDirectionality(it)) {
        Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> 1
        Character.DIRECTIONALITY_LEFT_TO_RIGHT -> -1
        else -> 0
    }
} > 0

/** Lets a list dissolve where it meets what is above and below it. */
internal fun Modifier.fadingEdges(): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        val fade = 36.dp.toPx()
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), 0f, fade), blendMode = BlendMode.DstIn)
        drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), size.height - fade, size.height), blendMode = BlendMode.DstIn)
    }
