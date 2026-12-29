package com.music.bitchord.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.autoplay
import com.music.bitchord.sharedui.resources.autoplay_empty_description
import com.music.bitchord.sharedui.resources.clear
import com.music.bitchord.sharedui.resources.close
import com.music.bitchord.sharedui.resources.drag_to_reorder
import com.music.bitchord.sharedui.resources.next_from
import com.music.bitchord.sharedui.resources.next_in_queue
import com.music.bitchord.sharedui.resources.now_playing
import com.music.bitchord.sharedui.resources.queue
import com.music.bitchord.sharedui.resources.remove_from_queue
import com.music.bitchord.sharedui.resources.shuffle
import com.music.bitchord.ui.components.Cover
import com.music.bitchord.ui.components.faded
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.icons.AppIcons
import com.music.bitchord.ui.theme.glass
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** What plays next: tap to jump, drag by the handle to reorder, swipe away to remove. */
@Composable
internal fun QueuePage(state: NowPlaying, actions: PlayerActions, onBack: () -> Unit, notice: @Composable () -> Unit) {
    val tracks = remember(state.queue, state.queueIndex) { splitQueue(state.queue, state.queueIndex) }
    val listState = rememberLazyListState()
    val drag = rememberQueueDrag(listState, tracks, actions.move)
    val reduceMotion by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxSize().align(Alignment.TopCenter)) {
            Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(AppIcons.ChevronDown, stringResource(Res.string.close), Modifier.size(30.dp)) }
                Text(stringResource(Res.string.queue), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 4.dp))
            }
            PlayModes(state, actions)
            Box(Modifier.weight(1f)) {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(bottom = 96.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    tracks.nowPlaying?.let { track ->
                        item(key = "now-heading") { SectionHeading(stringResource(Res.string.now_playing)) }
                        item(key = track.key) { QueueRow(track.song, Modifier.fillMaxWidth(), current = true) }
                    }
                    section(QueueSection.USER, tracks, drag, reduceMotion, actions) {
                        SectionHeading(stringResource(Res.string.next_in_queue)) {
                            TextButton(onClick = actions.clearQueue) { Text(stringResource(Res.string.clear)) }
                        }
                    }
                    section(QueueSection.CONTEXT, tracks, drag, reduceMotion, actions) {
                        val source = tracks.context.first().song.let { it.playbackSource ?: it.albumName }
                            ?: state.song.playbackSource ?: state.song.albumName
                        SectionHeading(if (source.isNullOrBlank()) stringResource(Res.string.queue) else stringResource(Res.string.next_from, source))
                    }
                    section(QueueSection.AUTOPLAY, tracks, drag, reduceMotion, actions) {
                        SectionHeading(stringResource(Res.string.autoplay))
                    }
                    if (state.autoplay && tracks.autoplay.isEmpty()) {
                        item(key = "autoplay-promise") {
                            Text(
                                stringResource(Res.string.autoplay_empty_description),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.padding(horizontal = GUTTER, vertical = 20.dp).faded(0.7f),
                            )
                        }
                    }
                }
                // The held row, drawn over the list where the finger is. Its own slot
                // stays behind, invisible, trading places with the rows it passes.
                drag.held?.let { held ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = MaterialTheme.shapes.medium,
                        shadowElevation = 6.dp,
                        modifier = Modifier.offset { IntOffset(0, drag.heldTop.roundToInt()) }.padding(horizontal = 8.dp),
                    ) {
                        QueueRow(held.song, Modifier.fillMaxWidth(), gutter = GUTTER - 8.dp) { Handle(Modifier) }
                    }
                }
            }
        }
        Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp)) { notice() }
    }
}

private val GUTTER = 24.dp

/** Shuffle, repeat and carrying on by itself: the three ways a queue can run. */
@Composable
private fun PlayModes(state: NowPlaying, actions: PlayerActions) {
    val haptics = rememberHaptics()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = GUTTER, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ModeButton(AppIcons.Shuffle, stringResource(Res.string.shuffle), state.shuffle, Modifier.weight(1f)) {
            haptics.play(Haptic.Select)
            actions.toggleShuffle()
        }
        ModeButton(
            if (state.repeatMode == RepeatModes.ONE) AppIcons.RepeatOne else AppIcons.Repeat,
            stringResource(repeatLabel(state.repeatMode)),
            state.repeatMode != RepeatModes.OFF,
            Modifier.weight(1f),
        ) {
            haptics.play(Haptic.Select)
            actions.cycleRepeat()
        }
        ModeButton(AppIcons.Infinity, stringResource(Res.string.autoplay), state.autoplay, Modifier.weight(1f)) {
            haptics.play(Haptic.Select)
            actions.toggleAutoplay()
        }
    }
}

@Composable
private fun ModeButton(icon: ImageVector, label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val glass = MaterialTheme.glass
    val shape = MaterialTheme.shapes.medium
    val ink = if (on) glass.onButton else MaterialTheme.colorScheme.onBackground
    Box(
        modifier
            .then(if (on) Modifier.clip(shape).background(glass.button) else Modifier.glass(shape))
            .toggleable(on, role = Role.Switch) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.padding(horizontal = 6.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SectionHeading(title: String, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = GUTTER, end = GUTTER - 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).faded(0.7f),
        )
        trailing()
    }
}

private fun LazyListScope.section(
    section: QueueSection,
    tracks: QueueTracks,
    drag: QueueDrag,
    reduceMotion: Boolean,
    actions: PlayerActions,
    heading: @Composable () -> Unit,
) {
    val rows = tracks[section]
    if (rows.isEmpty()) return
    item(key = "heading-$section") { heading() }
    items(rows, key = { it.key }) { track ->
        val held = drag.held?.key == track.key
        if (held) {
            // Scrolled far enough to be disposed, the row takes its gesture with it
            // and neither drag-end callback runs: the drag ends here.
            DisposableEffect(Unit) { onDispose { drag.end(track.key) } }
        }
        Removable(track, onRemove = actions.remove, modifier = if (held) Modifier.alpha(0f) else if (reduceMotion) Modifier else Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)) {
            QueueRow(
                track.song,
                Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = { actions.jumpTo(track.timelineIndex) },
                        onLongClick = { actions.openQueueSongMenu(track.song) },
                    ),
            ) {
                Handle(
                    Modifier.pointerInput(track.key) {
                        detectVerticalDragGestures(
                            onDragStart = { drag.start(track.key, section) },
                            onDragEnd = { drag.end(track.key) },
                            onDragCancel = { drag.end(track.key) },
                        ) { change, delta ->
                            change.consume()
                            drag.drag(delta)
                        }
                    },
                )
            }
        }
    }
}

/** Slides away towards the start to leave the queue; the notice below offers it back. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Removable(track: QueueTrack, onRemove: (Int) -> Unit, modifier: Modifier, content: @Composable () -> Unit) {
    val current by rememberUpdatedState(track)
    val haptics = rememberHaptics()
    val label = stringResource(Res.string.remove_from_queue)
    // Not saveable: a row taken back would come back already swiped away, and leave again.
    val density = LocalDensity.current
    val state = remember(track.key) {
        SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled, density, { true }, { it * 0.4f })
    }
    LaunchedEffect(state.currentValue) {
        if (state.currentValue == SwipeToDismissBoxValue.Settled) return@LaunchedEffect
        haptics.play(Haptic.Tick)
        onRemove(current.timelineIndex)
        // Still here a moment later: the player kept it, or it was taken back.
        delay(STAYED_MS)
        state.reset()
    }
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(
                Modifier
                    .fillMaxSize()
                    // The rows are see-through: only what one has slid away from is shown.
                    .drawWithContent {
                        val slid = runCatching { state.requireOffset() }.getOrDefault(0f)
                        if (slid < 0f) clipRect(left = size.width + slid) { this@drawWithContent.drawContent() }
                        if (slid > 0f) clipRect(right = slid) { this@drawWithContent.drawContent() }
                    }
                    .padding(horizontal = 8.dp).clip(MaterialTheme.shapes.medium).padding(horizontal = GUTTER),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(AppIcons.Trash, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            }
        },
        modifier = modifier.semantics {
            customActions = listOf(CustomAccessibilityAction(label) { onRemove(current.timelineIndex); true })
        },
    ) { content() }
}

private const val STAYED_MS = 600L

@Composable
private fun QueueRow(
    song: Song,
    modifier: Modifier = Modifier,
    current: Boolean = false,
    gutter: Dp = GUTTER,
    trailing: @Composable () -> Unit = {},
) {
    Row(modifier.padding(start = gutter, end = gutter - 12.dp).padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Cover(song.artworkAt(ROW_ART_PX), Modifier.size(46.dp), MaterialTheme.shapes.small)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                song.title,
                style = MaterialTheme.typography.titleSmall,
                color = if (current) MaterialTheme.colorScheme.primary else Color.Unspecified,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                song.artist,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.faded(0.7f),
            )
        }
        trailing()
    }
}

@Composable
private fun Handle(modifier: Modifier) {
    Box(modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Icon(
            AppIcons.DragHandle,
            contentDescription = stringResource(Res.string.drag_to_reorder),
            tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f),
            modifier = Modifier.size(22.dp),
        )
    }
}
