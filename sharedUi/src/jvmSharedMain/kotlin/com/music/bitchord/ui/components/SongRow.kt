package com.music.bitchord.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.downloaded
import com.music.bitchord.sharedui.resources.more
import com.music.bitchord.sharedui.resources.queue
import com.music.bitchord.ui.AppUi
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.icons.AppIcons
import kotlin.math.abs
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** One track, on every page that lists them. Swiping it queues it; holding it, or its dots, opens its menu. */
@Composable
fun SongRow(
    song: Song,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongPress: (() -> Unit)? = null,
    onMore: (() -> Unit)? = onLongPress,
    onSwipeToQueue: (() -> Unit)? = null,
    trackNumber: Int? = null,
    showDownloaded: Boolean = true,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
    selected: Boolean = false,
    /** Set where the row shares one pane of glass with its neighbours. */
    pane: PanePart? = null,
    gutter: Dp = if (pane == null) PAGE_GUTTER else PANE_GUTTER,
    trailing: (@Composable () -> Unit)? = null,
) {
    SwipeToQueueBox(onSwipeToQueue, if (pane == null) modifier else modifier.paneSlice(pane)) {
        MediaRow(
            title = song.title,
            subtitle = listOfNotNull(song.artist.takeIf { it.isNotBlank() }, song.downloadFormat).joinToString(" · "),
            thumbnailUrl = song.artworkAt(ROW_ART_PX),
            onClick = onClick,
            onLongPress = onLongPress,
            onMore = onMore,
            trackNumber = trackNumber,
            explicit = song.isExplicit == true,
            downloadedId = song.videoId.takeIf { showDownloaded },
            isCurrent = isCurrent,
            isPlaying = isPlaying,
            selected = selected,
            gutter = gutter,
            trailing = trailing,
        )
    }
}

/** A cover, two lines of text and what sits at the end of them: a track, an album, an artist or a past search. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaRow(
    title: String,
    subtitle: String,
    thumbnailUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongPress: (() -> Unit)? = null,
    onMore: (() -> Unit)? = null,
    trackNumber: Int? = null,
    explicit: Boolean = false,
    downloadedId: String? = null,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
    selected: Boolean = false,
    coverShape: Shape = MaterialTheme.shapes.small,
    coverIcon: ImageVector = AppIcons.MusicNote,
    gutter: Dp = PAGE_GUTTER,
    /** Stands where the cover would. */
    cover: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .then(if (selected) Modifier.background(colors.primaryContainer) else Modifier)
            .combinedClickable(onClick = onClick, onLongClick = onLongPress)
            .heightIn(min = 64.dp)
            .padding(start = gutter, end = if (onMore != null || trailing != null) 4.dp else gutter)
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(if (trackNumber == null) ROW_COVER else 28.dp), contentAlignment = Alignment.Center) {
            if (cover != null) cover()
            else if (trackNumber == null) Cover(thumbnailUrl, Modifier.fillMaxSize(), coverShape, icon = coverIcon)
            when {
                isCurrent && isPlaying -> PlayingBars()
                trackNumber != null -> Text(
                    "$trackNumber",
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isCurrent) colors.primary else colors.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            SongTitle(title, explicit, MaterialTheme.typography.titleMedium, if (isCurrent) colors.primary else colors.onBackground)
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (downloadedId != null) DownloadedBadge(downloadedId)
        if (selected) Icon(AppIcons.Check, contentDescription = null, tint = colors.primary, modifier = Modifier.size(22.dp))
        trailing?.invoke()
        if (onMore != null) MoreButton(onMore)
    }
}

@Composable
fun MoreButton(onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    IconButton(onClick, modifier.size(44.dp)) {
        Icon(AppIcons.More, contentDescription = stringResource(Res.string.more), tint = tint, modifier = Modifier.size(22.dp))
    }
}

/** A track's title, with the catalogue's explicit mark ahead of it. */
@Composable
fun SongTitle(title: String, explicit: Boolean, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (explicit) {
            Box(
                Modifier.size(15.dp).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.outline),
                contentAlignment = Alignment.Center,
            ) {
                Text("E", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.background)
            }
            Spacer(Modifier.width(6.dp))
        }
        Text(title, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
    }
}

/** The mark on a track that is already on the phone. */
@Composable
fun DownloadedBadge(videoId: String, modifier: Modifier = Modifier) {
    if (videoId !in AppUi.host.downloadedIds()) return
    Icon(
        AppIcons.Downloaded,
        contentDescription = stringResource(Res.string.downloaded),
        tint = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 8.dp).size(16.dp),
    )
}

/** Lets a row be swiped either way to queue it. It always slides back: nothing is removed. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeToQueueBox(onSwipeToQueue: (() -> Unit)?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    if (onSwipeToQueue == null) {
        Box(modifier) { content() }
        return
    }
    val haptics = rememberHaptics()
    val queue by rememberUpdatedState(onSwipeToQueue)
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value != SwipeToDismissBoxValue.Settled) {
                haptics.play(Haptic.Select)
                queue()
            }
            false
        },
        positionalThreshold = { width -> width * 0.4f },
    )
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        backgroundContent = {
            val colors = MaterialTheme.colorScheme
            Row(
                Modifier
                    .fillMaxSize()
                    // The rows are see-through, so this shows only where the row has slid away from.
                    .drawWithContent {
                        val slid = runCatching { state.requireOffset() }.getOrDefault(0f)
                        if (slid == 0f) return@drawWithContent
                        val left = if (slid > 0f) 0f else size.width + slid
                        clipRect(left = left, right = left + abs(slid)) { this@drawWithContent.drawContent() }
                    }
                    .background(colors.primaryContainer)
                    .padding(horizontal = PAGE_GUTTER),
                horizontalArrangement = if (state.dismissDirection == SwipeToDismissBoxValue.StartToEnd) Arrangement.Start else Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(AppIcons.PlayLast, contentDescription = null, tint = colors.onPrimaryContainer, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.queue), style = MaterialTheme.typography.labelLarge, color = colors.onPrimaryContainer)
            }
        },
    ) { content() }
}

/** Whether [PlayingBars] may move: off while the page they are on is covered or in the background. */
val LocalPlayingBarsMotion = compositionLocalOf { true }

/**
 * Three bars over the cover of the track that is playing.
 *
 * Asked for thirty frames a second rather than every one the screen can show:
 * a small mark must not keep a fast display drawing the whole page.
 */
@Composable
fun PlayingBars(modifier: Modifier = Modifier) {
    val elapsed = remember { mutableLongStateOf(0L) }
    val moving = LocalPlayingBarsMotion.current
    LaunchedEffect(moving) {
        if (!moving) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            delay(25)
            withFrameNanos { now ->
                elapsed.longValue += now - last
                last = now
            }
        }
    }
    Box(
        modifier.size(26.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center,
    ) {
        val color = MaterialTheme.colorScheme.onPrimary
        Canvas(Modifier.size(width = 13.dp, height = 11.dp)) {
            val bar = 3.dp.toPx()
            val gap = (size.width - bar * 3) / 2
            val at = elapsed.longValue / 1_000_000f
            for (index in 0 until 3) {
                val period = 900f + index * 230f
                val wave = abs((at / period + index * 0.31f) % 1f * 2f - 1f)
                val height = size.height * (0.35f + 0.65f * wave)
                drawRoundRect(color, Offset(index * (bar + gap), size.height - height), Size(bar, height), CornerRadius(bar / 2))
            }
        }
    }
}
