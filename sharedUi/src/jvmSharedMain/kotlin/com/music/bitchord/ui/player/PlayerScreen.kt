package com.music.bitchord.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.data.model.PLAYER_ART_PX
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.playback.PlaybackPosition
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.close
import com.music.bitchord.sharedui.resources.like
import com.music.bitchord.sharedui.resources.more
import com.music.bitchord.sharedui.resources.open_lyrics
import com.music.bitchord.sharedui.resources.pause
import com.music.bitchord.sharedui.resources.play
import com.music.bitchord.sharedui.resources.playing_from
import com.music.bitchord.sharedui.resources.playing_radio
import com.music.bitchord.sharedui.resources.queue
import com.music.bitchord.sharedui.resources.remove_from_liked
import com.music.bitchord.sharedui.resources.shuffle
import com.music.bitchord.sharedui.resources.sleep_timer
import com.music.bitchord.sharedui.resources.up_next
import com.music.bitchord.sharedui.resources.widget_next
import com.music.bitchord.sharedui.resources.widget_previous
import com.music.bitchord.ui.LyricsProviderState
import com.music.bitchord.ui.components.Cover
import com.music.bitchord.ui.components.WaveSeekBar
import com.music.bitchord.ui.components.faded
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.icons.AppIcons
import com.music.bitchord.ui.theme.Dusk
import kotlin.math.abs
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
        modifier = modifier.fillMaxSize().background(if (page == PlayerPage.LYRICS) Dusk.Night else playerBackground()),
    ) { shown ->
        when (shown) {
            PlayerPage.COVER -> CoverPage(state, position, actions, onPage)
            PlayerPage.LYRICS -> LyricsPage(state, position, lyrics, actions, onBack = { onPage(PlayerPage.COVER) })
            PlayerPage.QUEUE -> QueuePage(state, actions, onBack = { onPage(PlayerPage.COVER) }, notice = queueNotice)
        }
    }
}

/** The soft blue behind the cover: haze by day, night blue by night. */
@Composable
internal fun playerBackground(): Color = with(MaterialTheme.colorScheme) {
    if (background.luminance() > 0.5f) primaryContainer else surfaceContainer
}

@Composable
internal fun playerInk(): Color = with(MaterialTheme.colorScheme) {
    if (background.luminance() > 0.5f) Dusk.Ink else onBackground
}

@Composable
private fun CoverPage(state: NowPlaying, position: PlaybackPosition, actions: PlayerActions, onPage: (PlayerPage) -> Unit) {
    Surface(color = playerBackground(), contentColor = playerInk(), modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            if (maxWidth > maxHeight) {
                Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                    PlayerCover(state, actions, Modifier.fillMaxHeight().padding(vertical = 20.dp).aspectRatio(1f, matchHeightConstraintsFirst = true))
                    Spacer(Modifier.width(28.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                        CoverTopRow(state.song, state.sleepTimerOn, actions)
                        TrackHeading(state, actions)
                        SeekSection(state, position, actions, MaterialTheme.colorScheme.primary)
                        Transport(state, actions, big = 60)
                        PageButtons(state, actions, onPage)
                    }
                }
            } else {
                Column(
                    Modifier.fillMaxSize().widthIn(max = 560.dp).align(Alignment.TopCenter).padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CoverTopRow(state.song, state.sleepTimerOn, actions)
                    // The cover takes what the controls leave, and stays square.
                    Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                        PlayerCover(state, actions, Modifier.aspectRatio(1f))
                    }
                    Spacer(Modifier.height(12.dp))
                    TrackHeading(state, actions)
                    Spacer(Modifier.height(6.dp))
                    SeekSection(state, position, actions, MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(4.dp))
                    Transport(state, actions, big = 76)
                    Spacer(Modifier.height(12.dp))
                    PageButtons(state, actions, onPage)
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

/** What the player is playing out of, in the caption's words. */
@Composable
private fun playingFrom(song: Song): String = song.radioName?.let { stringResource(Res.string.playing_radio, it) }
    ?: stringResource(Res.string.playing_from, song.playbackSource ?: song.albumName ?: stringResource(Res.string.queue))

@Composable
private fun CoverTopRow(song: Song, sleepTimerOn: Boolean, actions: PlayerActions) {
    Row(Modifier.fillMaxWidth().height(60.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = actions.close, modifier = Modifier.hang(start = true)) {
            Icon(AppIcons.ChevronDown, contentDescription = stringResource(Res.string.close), modifier = Modifier.size(30.dp))
        }
        Text(
            playingFrom(song),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .clip(CircleShape)
                .clickable(onClick = actions.openSource)
                .padding(horizontal = 12.dp, vertical = 6.dp),
        )
        IconButton(onClick = actions.openSleepTimer, modifier = Modifier.hang(start = false)) {
            Icon(
                AppIcons.SleepTimer,
                contentDescription = stringResource(Res.string.sleep_timer),
                tint = if (sleepTimerOn) MaterialTheme.colorScheme.primary else playerInk().copy(alpha = 0.75f),
                modifier = Modifier.size(23.dp),
            )
        }
    }
}

/** Lines an icon button's glyph up with the content's edge rather than its own touch area. */
@Composable
internal fun Modifier.hang(start: Boolean): Modifier {
    val ltr = LocalLayoutDirection.current == LayoutDirection.Ltr
    return absoluteOffset(x = if (start == ltr) (-10).dp else 10.dp)
}

@Composable
private fun PlayerCover(state: NowPlaying, actions: PlayerActions, modifier: Modifier) {
    val current by rememberUpdatedState(state)
    val haptics = rememberHaptics()
    Cover(
        url = state.song.artworkAt(PLAYER_ART_PX),
        shape = MaterialTheme.shapes.extraLarge,
        noteSize = 72.dp,
        modifier = modifier.pointerInput(Unit) {
            // A swipe across the cover changes track, leftwards for the next one.
            var pulled = 0f
            detectHorizontalDragGestures(
                onDragStart = { pulled = 0f },
                onDragEnd = {
                    when {
                        abs(pulled) < 56.dp.toPx() -> Unit
                        pulled < 0f && current.hasNext -> { haptics.play(Haptic.SkipNext); actions.next() }
                        pulled > 0f -> { haptics.play(Haptic.SkipPrevious); actions.previous() }
                    }
                },
            ) { change, delta ->
                change.consume()
                pulled += delta
            }
        },
    )
}

@Composable
private fun TrackHeading(state: NowPlaying, actions: PlayerActions) {
    val song = state.song
    val haptics = rememberHaptics()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                song.title,
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 1,
                // The marquee cuts whatever leaves its box, and the tail of a ح does.
                modifier = Modifier.fillMaxWidth().basicMarquee().padding(bottom = 6.dp),
            )
            ArtistNames(song, actions.openArtist)
        }
        state.liked?.let { liked ->
            IconButton(onClick = { haptics.play(if (liked) Haptic.ToggleOff else Haptic.ToggleOn); actions.toggleLike() }) {
                Icon(
                    if (liked) AppIcons.HeartFilled else AppIcons.Heart,
                    contentDescription = stringResource(if (liked) Res.string.remove_from_liked else Res.string.like),
                    tint = if (liked) MaterialTheme.colorScheme.primary else playerInk(),
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        IconButton(onClick = actions.openMenu, modifier = Modifier.hang(start = false)) {
            Icon(AppIcons.More, contentDescription = stringResource(Res.string.more))
        }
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
                style = MaterialTheme.typography.bodyLarge,
                color = playerInk(),
                maxLines = 1,
                modifier = Modifier.faded(0.75f).clickable { onOpen(credit.browseId, credit.name) },
            )
        }
    }
}

@Composable
internal fun SeekSection(state: NowPlaying, position: PlaybackPosition, actions: PlayerActions, color: Color, middle: @Composable () -> Unit = {}) {
    val scrub = rememberPlayerScrub(state.song.videoId, position, state.durationMs)
    val content = LocalContentColor.current
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(Modifier.fillMaxWidth()) {
            WaveSeekBar(
                fraction = { scrub.shown(position.positionMs, state.durationMs) },
                onScrub = scrub::drag,
                onScrubEnd = { scrub.release(actions.seekFraction) },
                color = color,
                trackColor = content.copy(alpha = 0.26f),
                enabled = state.durationMs > 0,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                val elapsed by remember(state.durationMs) {
                    derivedStateOf { clock((scrub.shown(position.positionMs, state.durationMs) * state.durationMs).toLong()) }
                }
                Text(elapsed, style = MaterialTheme.typography.labelMedium)
                middle()
                Text(if (state.durationMs > 0) clock(state.durationMs) else "", style = MaterialTheme.typography.labelMedium)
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

@Composable
private fun Transport(state: NowPlaying, actions: PlayerActions, big: Int) {
    val haptics = rememberHaptics()
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(36.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { haptics.play(Haptic.SkipPrevious); actions.previous() }, Modifier.size(56.dp)) {
                Icon(AppIcons.Previous, stringResource(Res.string.widget_previous), Modifier.size(38.dp))
            }
            Surface(
                onClick = { haptics.play(if (state.isPlaying) Haptic.Pause else Haptic.Resume); actions.playPause() },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(big.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (state.isLoading) {
                        CircularProgressIndicator(Modifier.size(30.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 3.dp)
                    } else {
                        Icon(
                            if (state.isPlaying) AppIcons.Pause else AppIcons.Play,
                            stringResource(if (state.isPlaying) Res.string.pause else Res.string.play),
                            Modifier.size(38.dp),
                        )
                    }
                }
            }
            IconButton(onClick = { haptics.play(Haptic.SkipNext); actions.next() }, Modifier.size(56.dp), enabled = state.hasNext) {
                Icon(AppIcons.Next, stringResource(Res.string.widget_next), Modifier.size(38.dp))
            }
        }
    }
}

@Composable
private fun PageButtons(state: NowPlaying, actions: PlayerActions, onPage: (PlayerPage) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        PageButton(AppIcons.Lyrics, stringResource(Res.string.open_lyrics)) { onPage(PlayerPage.LYRICS) }
        PageButton(AppIcons.Shuffle, stringResource(Res.string.shuffle), active = state.shuffle, onClick = actions.toggleShuffle)
        PageButton(AppIcons.Queue, stringResource(Res.string.up_next)) { onPage(PlayerPage.QUEUE) }
    }
}

@Composable
private fun PageButton(icon: ImageVector, label: String, active: Boolean = false, onClick: () -> Unit) {
    val tint = if (active) MaterialTheme.colorScheme.primary else playerInk()
    Column(
        Modifier.clip(MaterialTheme.shapes.medium).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(25.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = tint)
    }
}
