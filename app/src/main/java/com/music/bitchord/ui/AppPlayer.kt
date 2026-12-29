package com.music.bitchord.ui

import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.playback.PlayerState
import com.music.bitchord.playback.QueueScreenUndo
import com.music.bitchord.playback.QueueShuffle
import com.music.bitchord.playback.SleepTimer
import com.music.bitchord.ui.components.Notice
import com.music.bitchord.ui.components.NoticeHost
import com.music.bitchord.ui.player.NowPlaying
import com.music.bitchord.ui.player.PlayerActions
import com.music.bitchord.ui.player.PlayerLyrics
import com.music.bitchord.ui.player.PlayerScreen
import com.music.bitchord.ui.player.PlayerSheet

/** The full player over everything, drawn from what the playback service says. */
@Composable
fun AppPlayer(app: AppState, player: PlayerState) {
    val viewModel = app.viewModel
    val playing = player.song ?: return
    val songProviders by AppSettings.songLyricsProviders.collectAsStateWithLifecycle()
    LaunchedEffect(playing.videoId, player.durationMs, songProviders) {
        val duration = player.durationMs.takeIf { it > 0L } ?: playing.durationMillis()
        viewModel.loadLyrics(playing.videoId, playing.title, playing.artist, duration, playing.albumName, playing.localUri)
    }
    val reduceMotion by AppSettings.effectiveEcoMode.collectAsStateWithLifecycle()
    PlayerSheet(app.player, reduceMotion) {
        val song = app.playback.named(playing.withLinks())
        val signedIn by viewModel.signedIn.collectAsStateWithLifecycle()
        val shuffle by QueueShuffle.enabled.collectAsStateWithLifecycle()
        val autoplay by AppSettings.autoplay.collectAsStateWithLifecycle()
        val timer by SleepTimer.deadline.collectAsStateWithLifecycle()
        val timerAtTrackEnd by SleepTimer.afterTrack.collectAsStateWithLifecycle()
        val lines by viewModel.lyrics.collectAsStateWithLifecycle()
        val source by viewModel.lyricsSource.collectAsStateWithLifecycle()
        val checked by viewModel.lyricsChecked.collectAsStateWithLifecycle()
        val providers by viewModel.lyricsProviderStates.collectAsStateWithLifecycle()
        val undo by QueueScreenUndo.notice.collectAsStateWithLifecycle()
        val likeable = signedIn || song.localUri != null
        PlayerScreen(
            state = NowPlaying(
                song = song,
                isPlaying = player.isPlaying,
                isLoading = player.isLoading,
                durationMs = player.durationMs,
                queue = player.queue,
                queueIndex = player.queueIndex,
                hasPrevious = player.hasPrevious,
                hasNext = player.hasNext,
                repeatMode = player.repeatMode,
                shuffle = shuffle,
                autoplay = autoplay,
                liked = if (likeable) viewModel.likeStatus(song) == LikeStatus.LIKE else null,
                sleepTimerOn = timer != null || timerAtTrackEnd,
            ),
            position = player.position,
            lyrics = PlayerLyrics(lines, source, checked && lines.isNullOrEmpty(), providers, songProviders[song.videoId]),
            page = app.playerPage,
            onPage = { app.playerPage = it },
            actions = app.playerActions(song),
            reduceMotion = reduceMotion,
            queueNotice = {
                NoticeHost(
                    undo?.let { Notice(it.token.hashCode(), it.message) },
                    Modifier.navigationBarsPadding(),
                    stringResource(R.string.queue_undo_action),
                ) { undo?.let { app.playback.undoQueueEdit(it.token) } }
            },
        )
    }
}

private fun AppState.playerActions(song: Song) = PlayerActions(
    close = player::close,
    playPause = playback::playPause,
    next = playback::next,
    previous = playback::previous,
    seekFraction = playback::seekFraction,
    seekTo = playback::seekTo,
    toggleLike = { viewModel.toggleLike(song) },
    toggleShuffle = playback::toggleShuffle,
    cycleRepeat = playback::cycleRepeat,
    toggleAutoplay = playback::toggleAutoplay,
    openSleepTimer = { sheet = Sheet.SleepTimer },
    openMenu = { sheet = Sheet.SongMenu(song, playing = true) },
    openSource = { openSource(song) },
    openArtist = ::openArtist,
    jumpTo = playback::jumpTo,
    move = playback::move,
    remove = playback::remove,
    clearQueue = playback::clearQueue,
    openQueueSongMenu = { sheet = Sheet.SongMenu(it, inQueue = true) },
    chooseLyricsProvider = viewModel::selectLyricsProvider,
    forgetLyricsProvider = { viewModel.clearSongLyricsProvider(song.videoId) },
    download = { downloads.start(listOf(song)) }.takeIf { song.localUri == null },
    share = { share(songUrl(song.videoId), song.title) }.takeIf { song.localUri == null },
    makeLyricsVideo = { sheet = Sheet.LyricsVideo(it) },
)

/** Whether [song] is liked: on the account, or on this phone for one of its own files. */
@Composable
internal fun MainViewModel.likeStatus(song: Song): LikeStatus {
    val statuses by likeStatuses.collectAsStateWithLifecycle()
    val onPhone by OfflinePlaylists.liked.collectAsStateWithLifecycle()
    val uri = song.localUri ?: return statuses[song.videoId] ?: LikeStatus.INDIFFERENT
    return if (uri in onPhone) LikeStatus.LIKE else LikeStatus.INDIFFERENT
}

internal fun MainViewModel.toggleLike(song: Song) {
    if (song.localUri != null) OfflinePlaylists.toggleLike(song) else toggleLike(song.videoId)
}

/** This song with the album and artist pages it belongs to, looked up when it came without them. */
@Composable
internal fun Song.withLinks(onResolving: (Boolean) -> Unit = {}): Song {
    val missing = localUri == null && videoId.isNotBlank() && (albumId == null || artistId == null)
    var links by remember(videoId) { mutableStateOf<Song?>(null) }
    LaunchedEffect(videoId, missing) {
        if (!missing) return@LaunchedEffect
        onResolving(true)
        links = YtMusicRepository.trackLinks(videoId).getOrNull()
        onResolving(false)
    }
    val found = links ?: return this
    return copy(
        artistId = artistId ?: found.artistId,
        albumId = albumId ?: found.albumId,
        albumName = albumName ?: found.albumName,
    )
}
