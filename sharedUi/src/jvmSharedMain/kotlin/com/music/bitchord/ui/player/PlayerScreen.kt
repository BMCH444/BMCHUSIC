package com.music.bitchord.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.data.model.PLAYER_ART_PX
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.close
import com.music.bitchord.sharedui.resources.download
import com.music.bitchord.sharedui.resources.downloaded
import com.music.bitchord.sharedui.resources.more
import com.music.bitchord.sharedui.resources.no_lyrics_for_track
import com.music.bitchord.sharedui.resources.open_lyrics
import com.music.bitchord.sharedui.resources.play
import com.music.bitchord.sharedui.resources.playing_from
import com.music.bitchord.sharedui.resources.playing_radio
import com.music.bitchord.sharedui.resources.queue
import com.music.bitchord.sharedui.resources.repeat_all
import com.music.bitchord.sharedui.resources.repeat_off
import com.music.bitchord.sharedui.resources.repeat_one
import com.music.bitchord.sharedui.resources.share
import com.music.bitchord.sharedui.resources.shuffle
import com.music.bitchord.sharedui.resources.sleep_timer
import com.music.bitchord.sharedui.resources.up_next
import com.music.bitchord.sharedui.resources.widget_next
import com.music.bitchord.sharedui.resources.widget_previous
import com.music.bitchord.ui.AppUi
import com.music.bitchord.ui.LyricsProviderState
import com.music.bitchord.ui.components.Cover
import com.music.bitchord.ui.components.LikeButton
import com.music.bitchord.ui.components.LocalStill
import com.music.bitchord.ui.components.PlayButton
import com.music.bitchord.ui.components.SeekBar
import com.music.bitchord.ui.components.meltingAway
import com.music.bitchord.ui.components.rememberCoverLight
import com.music.bitchord.ui.components.trackSlide
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.icons.AppIcons
import com.music.bitchord.ui.theme.NightColors
import com.music.bitchord.ui.theme.glass
import com.music.bitchord.ui.theme.pageLight
import kotlin.math.abs
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The three faces of the full player. */
enum class PlayerPage { COVER, LYRICS, QUEUE }

/** What is playing and how, everything but the ticking position. */
data class NowPlaying(
    val song: Song,
    val isPlaying: Boolean,
    val isLoading: Boolean,
    val durationMs: Long,
    val queue: List<Song>,
    val queueIndex: Int,
    val hasPrevious: Boolean,
    val hasNext: Boolean,
    val repeatMode: Int,
    val shuffle: Boolean,
    val autoplay: Boolean,
    /** Null where the track cannot be liked: a YouTube track, signed out. */
    val liked: Boolean?,
    val sleepTimerOn: Boolean,
)

/** The words of the track, where they came from, and how the other sources did. */
data class PlayerLyrics(
    val lines: List<LyricLine>?,
    val source: LyricsSource?,
    val unavailable: Boolean,
    val providers: Map<LyricsSource, LyricsProviderState> = emptyMap(),
    /** The source the user picked for this very song, if they did. */
    val remembered: LyricsSource? = null,
)

/** Everything the player can ask of the app around it. */
class PlayerActions(
    val close: () -> Unit,
    val playPause: () -> Unit,
    val next: () -> Unit,
    val previous: () -> Unit,
    val seekFraction: (Float) -> Unit,
    val seekTo: (Long) -> Unit,
    val toggleLike: () -> Unit,
    val toggleShuffle: () -> Unit,
    val cycleRepeat: () -> Unit,
    val toggleAutoplay: () -> Unit,
    val openSleepTimer: () -> Unit,
    val openMenu: () -> Unit,
    val openSource: () -> Unit,
    val openArtist: (id: String?, name: String) -> Unit,
    val jumpTo: (Int) -> Unit,
    val move: (from: Int, to: Int) -> Unit,
    val remove: (Int) -> Unit,
    val clearQueue: () -> Unit,
    val openQueueSongMenu: (Song) -> Unit,
    val chooseLyricsProvider: (LyricsSource) -> Unit,
    val forgetLyricsProvider: () -> Unit,
    /** Null for the phone's own files, which are here already and have no link. */
    val download: (() -> Unit)?,
    val share: (() -> Unit)?,
    val makeLyricsVideo: (LyricsVideoExportRequest) -> Unit,
)

@Composable
fun PlayerScreen(
    state: NowPlaying,
    position: PlaybackPosition,
    lyrics: PlayerLyrics,
    page: PlayerPage,
    onPage: (PlayerPage) -> Unit,
    actions: PlayerActions,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
    /** Shown at the foot of the queue: the offer to take back the last removal. */
    queueNotice: @Composable () -> Unit = {},
) {
    PlayerBackHandler(enabled = true) { if (page == PlayerPage.COVER) actions.close() else onPage(PlayerPage.COVER) }
    // Night by day as well: the page is lit by the cover, and any cover reads under white.
    MaterialTheme(NightColors, MaterialTheme.shapes, MaterialTheme.typography) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
            val light = rememberCoverLight(state.song.artworkAt(ROW_ART_PX), still = reduceMotion)
            AnimatedContent(
                targetState = page,
                transitionSpec = {
                    when {
                        reduceMotion -> EnterTransition.None togetherWith ExitTransition.None
                        targetState == PlayerPage.COVER -> fadeIn() togetherWith (slideOutVertically { it / 6 } + fadeOut())
                        else -> (slideInVertically { it / 6 } + fadeIn()) togetherWith fadeOut()
                    }
                },
                label = "playerPage",
                modifier = modifier.fillMaxSize().pageLight(light),
            ) { shown ->
                when (shown) {
                    PlayerPage.COVER -> CoverPage(state, position, lyrics, actions, onPage)
                    PlayerPage.LYRICS -> LyricsPage(state, position, lyrics, actions, onBack = { onPage(PlayerPage.COVER) })
                    PlayerPage.QUEUE -> QueuePage(state, actions, onBack = { onPage(PlayerPage.COVER) }, notice = queueNotice)
                }
            }
        }
    }
}

@Composable
private fun CoverPage(
    state: NowPlaying,
    position: PlaybackPosition,
    lyrics: PlayerLyrics,
    actions: PlayerActions,
    onPage: (PlayerPage) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth > maxHeight) {
            Row(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SwipedCover(state, actions, Modifier.fillMaxHeight().padding(vertical = 20.dp).aspectRatio(1f, matchHeightConstraintsFirst = true), MaterialTheme.shapes.extraLarge)
                Spacer(Modifier.width(20.dp))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
                    CoverTopRow(state.song, actions)
                    ControlPane(state, position, actions, onPage)
                    Spacer(Modifier.height(10.dp))
                    LyricsPane(position, lyrics) { onPage(PlayerPage.LYRICS) }
                }
            }
        } else {
            // Covers are square: a little is cut from the sides so it stands taller, and it melts into the page below.
            SwipedCover(
                state,
                actions,
                Modifier.fillMaxWidth().height(minOf(maxWidth * 1.2f, maxHeight * 0.62f)).meltingAway(Color.Black),
                RectangleShape,
            )
            Column(
                Modifier.fillMaxSize().widthIn(max = 600.dp).align(Alignment.TopCenter).navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CoverTopRow(state.song, actions, Modifier.statusBarsPadding().padding(horizontal = 12.dp))
                Spacer(Modifier.weight(1f))
                ControlPane(state, position, actions, onPage, Modifier.padding(horizontal = 14.dp))
                Spacer(Modifier.height(10.dp))
                LyricsPane(position, lyrics, Modifier.padding(horizontal = 14.dp)) { onPage(PlayerPage.LYRICS) }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

/** What the player is playing out of, in the caption's words. */
@Composable
private fun playingFrom(song: Song): String = song.radioName?.let { stringResource(Res.string.playing_radio, it) }
    ?: stringResource(Res.string.playing_from, song.playbackSource ?: song.albumName ?: stringResource(Res.string.queue))

@Composable
private fun CoverTopRow(song: Song, actions: PlayerActions, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().height(60.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = actions.close) {
            Icon(AppIcons.ChevronDown, contentDescription = stringResource(Res.string.close), modifier = Modifier.size(30.dp))
        }
        Text(
            playingFrom(song),
            style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .clip(CircleShape)
                .clickable(onClick = actions.openSource)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        )
        IconButton(onClick = actions.openMenu) {
            Icon(AppIcons.More, contentDescription = stringResource(Res.string.more))
        }
    }
}

private data class ShownCover(val id: String, val url: String?, val index: Int)

/** The cover. It follows the finger sideways, and lets go into the next track, or the last. */
@Composable
private fun SwipedCover(state: NowPlaying, actions: PlayerActions, modifier: Modifier, shape: Shape) {
    val current by rememberUpdatedState(state)
    val act by rememberUpdatedState(actions)
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val still = LocalStill.current
    val slid = remember { Animatable(0f) }
    val context = LocalPlatformContext.current
    // The cover to come is fetched ahead, so it slides in as a picture.
    val upcoming = state.queue.getOrNull(state.queueIndex + 1)?.artworkAt(PLAYER_ART_PX)
    LaunchedEffect(upcoming) {
        if (upcoming != null) SingletonImageLoader.get(context).enqueue(ImageRequest.Builder(context).data(upcoming).build())
    }
    Box(
        modifier.pointerInput(Unit) {
            var pulled = 0f
            fun settle() {
                scope.launch { slid.animateTo(0f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow)) }
            }
            detectHorizontalDragGestures(
                onDragStart = { pulled = 0f },
                onDragCancel = ::settle,
                onDragEnd = {
                    when {
                        abs(pulled) < 56.dp.toPx() -> Unit
                        pulled < 0f && current.hasNext -> { haptics.play(Haptic.SkipNext); act.next() }
                        pulled > 0f -> { haptics.play(Haptic.SkipPrevious); act.previous() }
                    }
                    settle()
                },
            ) { change, delta ->
                change.consume()
                pulled += delta
                scope.launch { slid.snapTo(pulled * 0.5f) }
            }
        },
    ) {
        AnimatedContent(
            targetState = ShownCover(state.song.videoId, state.song.artworkAt(PLAYER_ART_PX), state.queueIndex),
            contentKey = { it.id },
            transitionSpec = {
                if (still) EnterTransition.None togetherWith ExitTransition.None
                else trackSlide(targetState.index >= initialState.index, 1)
            },
            label = "playerCover",
            modifier = Modifier.fillMaxSize().graphicsLayer { translationX = slid.value },
        ) { shown -> Cover(shown.url, Modifier.fillMaxSize(), shape, noteSize = 72.dp) }
    }
}

/** Everything that acts on the song, on one pane. */
@Composable
private fun ControlPane(
    state: NowPlaying,
    position: PlaybackPosition,
    actions: PlayerActions,
    onPage: (PlayerPage) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().glass(RoundedCornerShape(32.dp)).padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 8.dp)) {
        TrackHeading(state, actions)
        Spacer(Modifier.height(4.dp))
        SeekSection(state, position, actions)
        Transport(state, actions, big = 68.dp)
        Spacer(Modifier.height(6.dp))
        SideButtons(state, actions, onPage)
    }
}

@Composable
private fun TrackHeading(state: NowPlaying, actions: PlayerActions) {
    val song = state.song
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Cover(song.artworkAt(ROW_ART_PX), Modifier.size(54.dp), RoundedCornerShape(15.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                song.title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                // The marquee cuts whatever leaves its box, and the tail of a ح does.
                modifier = Modifier.fillMaxWidth().basicMarquee().padding(bottom = 4.dp),
            )
            ArtistNames(song, actions.openArtist)
        }
        state.liked?.let { LikeButton(it, actions.toggleLike, Modifier.offset(x = 8.dp)) }
    }
}

/** Every credited artist, each leading to their own page. */
@Composable
private fun ArtistNames(song: Song, onOpen: (String?, String) -> Unit) {
    val credits = remember(song.artist, song.artists, song.artistId) { artistCredits(song.artist, song.artists, song.artistId) }
    Row(Modifier.basicMarquee().padding(bottom = 4.dp)) {
        credits.forEachIndexed { index, credit ->
            Text(
                credit.name + if (index < credits.lastIndex) "، ".takeIf { isRtl(credit.name) } ?: ", " else "",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.clickable { onOpen(credit.browseId, credit.name) },
            )
        }
    }
}

@Composable
internal fun SeekSection(state: NowPlaying, position: PlaybackPosition, actions: PlayerActions) {
    val scrub = rememberPlayerScrub(state.song.videoId, position, state.durationMs)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(Modifier.fillMaxWidth()) {
            SeekBar(
                fraction = { scrub.shown(position.positionMs, state.durationMs) },
                onScrub = scrub::drag,
                onScrubEnd = { scrub.release(actions.seekFraction) },
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.24f),
                enabled = state.durationMs > 0,
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                val elapsed by remember(state.durationMs) {
                    derivedStateOf { clock((scrub.shown(position.positionMs, state.durationMs) * state.durationMs).toLong()) }
                }
                val muted = MaterialTheme.colorScheme.onSurfaceVariant
                Text(elapsed, style = MaterialTheme.typography.labelMedium, color = muted)
                Text(if (state.durationMs > 0) clock(state.durationMs) else "", style = MaterialTheme.typography.labelMedium, color = muted)
            }
        }
    }
}

/** Minutes and seconds, with hours only when there are some. */
internal fun clock(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val hours = total / 3600
    val rest = "${(total / 60 % 60).let { if (hours > 0) it.toString().padStart(2, '0') else it.toString() }}:${(total % 60).toString().padStart(2, '0')}"
    return if (hours > 0) "$hours:$rest" else rest
}

/** Shuffle, back, play, on and repeat: in that order whatever the language, as on every player. */
@Composable
internal fun Transport(state: NowPlaying, actions: PlayerActions, big: Dp) {
    val haptics = rememberHaptics()
    val primary = MaterialTheme.colorScheme.primary
    val quiet = LocalContentColor.current.copy(alpha = 0.8f)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { haptics.play(Haptic.Select); actions.toggleShuffle() }, Modifier.offset(x = (-12).dp)) {
                Icon(AppIcons.Shuffle, stringResource(Res.string.shuffle), Modifier.size(24.dp), if (state.shuffle) primary else quiet)
            }
            IconButton(onClick = { haptics.play(Haptic.SkipPrevious); actions.previous() }, Modifier.size(56.dp)) {
                Icon(AppIcons.Previous, stringResource(Res.string.widget_previous), Modifier.size(40.dp))
            }
            PlayButton(
                state.isPlaying,
                { haptics.play(if (state.isPlaying) Haptic.Pause else Haptic.Resume); actions.playPause() },
                size = big,
                isLoading = state.isLoading,
            )
            IconButton(onClick = { haptics.play(Haptic.SkipNext); actions.next() }, Modifier.size(56.dp), enabled = state.hasNext) {
                Icon(AppIcons.Next, stringResource(Res.string.widget_next), Modifier.size(40.dp))
            }
            IconButton(onClick = { haptics.play(Haptic.Select); actions.cycleRepeat() }, Modifier.offset(x = 12.dp)) {
                Icon(
                    if (state.repeatMode == RepeatModes.ONE) AppIcons.RepeatOne else AppIcons.Repeat,
                    stringResource(repeatLabel(state.repeatMode)),
                    Modifier.size(24.dp),
                    if (state.repeatMode != RepeatModes.OFF) primary else quiet,
                )
            }
        }
    }
}

internal fun repeatLabel(mode: Int): StringResource = when (mode) {
    RepeatModes.ONE -> Res.string.repeat_one
    RepeatModes.ALL -> Res.string.repeat_all
    else -> Res.string.repeat_off
}

/** What else can be done with the song, small, under the transport. */
@Composable
private fun SideButtons(state: NowPlaying, actions: PlayerActions, onPage: (PlayerPage) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val saved = state.song.videoId in AppUi.host.downloadedIds()
    @Composable
    fun Side(icon: ImageVector, label: StringResource, active: Boolean = false, onClick: () -> Unit) = IconButton(onClick) {
        Icon(icon, stringResource(label), Modifier.size(23.dp), if (active) colors.primary else colors.onBackground)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Side(AppIcons.SleepTimer, Res.string.sleep_timer, state.sleepTimerOn, actions.openSleepTimer)
        actions.download?.let {
            if (saved) Side(AppIcons.Downloaded, Res.string.downloaded, active = true, onClick = actions.openMenu)
            else Side(AppIcons.Download, Res.string.download, onClick = it)
        }
        actions.share?.let { Side(AppIcons.Share, Res.string.share, onClick = it) }
        Side(AppIcons.Queue, Res.string.up_next) { onPage(PlayerPage.QUEUE) }
    }
}

/** The line being sung, on a pane that opens, or is pulled up, into all of the words. */
@Composable
private fun LyricsPane(position: PlaybackPosition, lyrics: PlayerLyrics, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    val open by rememberUpdatedState(onOpen)
    val line by remember(lyrics.lines) {
        derivedStateOf { lyrics.lines?.lastOrNull { it.timeMs in 1..position.positionMs && it.text.isNotBlank() }?.text }
    }
    Row(
        modifier
            .fillMaxWidth()
            .glass(RoundedCornerShape(26.dp))
            .pointerInput(Unit) {
                var pulled = 0f
                detectVerticalDragGestures(
                    onDragStart = { pulled = 0f },
                    onDragEnd = { if (pulled < -20.dp.toPx()) open() },
                ) { change, delta ->
                    change.consume()
                    pulled += delta
                }
            }
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(start = 20.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.open_lyrics), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                line ?: if (lyrics.unavailable) stringResource(Res.string.no_lyrics_for_track) else "",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(AppIcons.ChevronUp, contentDescription = null, modifier = Modifier.size(26.dp))
    }
}
