package com.music.bitchord.ui

import android.content.Context
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.music.bitchord.R
import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.QueueTier
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.playback.BoundedQueuePlanner
import com.music.bitchord.playback.PlayerState
import com.music.bitchord.playback.QueueCoordinator
import com.music.bitchord.playback.QueueCoordinator.asQueueEntry
import com.music.bitchord.playback.QueueShuffle
import com.music.bitchord.playback.QueueSource
import com.music.bitchord.playback.beginRadioQueue
import com.music.bitchord.playback.clearUserQueueWithUndo
import com.music.bitchord.playback.commitRadioQueue
import com.music.bitchord.playback.fromAutoplay
import com.music.bitchord.playback.loadAutoplayTracks
import com.music.bitchord.playback.playBoundedContext
import com.music.bitchord.playback.playSongs
import com.music.bitchord.playback.removeQueueItemWithUndo
import com.music.bitchord.playback.replayFromHistory
import com.music.bitchord.playback.toMediaItem
import com.music.bitchord.playback.toSong
import com.music.bitchord.playback.toggleAutoplay
import com.music.bitchord.playback.toggleShuffle
import com.music.bitchord.playback.undoQueueEdit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private const val RADIO_TRACKS = 24

/** A seek stops short of the end, which would otherwise skip to the next track. */
private const val SEEK_END_GUARD_MS = 1_000L

/**
 * What the pages and the player can do to the music: start it, line it up, move
 * through it. Everything here is a no-op until the playback service has bound.
 *
 * @param notify says on screen that something was queued.
 */
@Stable
class PlaybackActions(
    private val context: Context,
    private val scope: CoroutineScope,
    private val notify: (String) -> Unit,
) {
    var controller: MediaController? = null
    var player = PlayerState()

    /** Counts requests to play, so a slow one is dropped once another has been made. */
    private var request = 0

    /** The song a radio was started from while it was playing, by id and title. */
    private var radioSeed by mutableStateOf<Pair<String, String>?>(null)

    private val queueSource get() = QueueSource(context.getString(R.string.queue), PlaybackSourceType.QUEUE)

    private fun MediaController.timeline(): List<Song> =
        player.queue.takeIf { it.size == mediaItemCount } ?: (0 until mediaItemCount).map { getMediaItemAt(it).toSong() }

    /** Plays [songs] from [startIndex], keeping what the listener queued by hand. */
    fun playFrom(
        songs: List<Song>,
        startIndex: Int,
        source: QueueSource,
        /** Loads only the songs around the one playing, and the rest as it gets there. */
        bounded: Boolean = false,
        continuation: String? = null,
    ) {
        if (songs.isEmpty()) return
        val index = startIndex.coerceIn(songs.indices)
        request++
        radioSeed = null
        scope.launch {
            val c = controller ?: return@launch
            if (bounded || songs.size > BoundedQueuePlanner.MAX_PHYSICAL_CONTEXT) {
                c.playBoundedContext(songs, index, source, continuation)
            } else {
                val result = QueueCoordinator.buildContextQueue(c.timeline(), c.currentMediaItemIndex, songs, index, source)
                c.playSongs(result.timeline, result.startIndex)
            }
        }
    }

    /** Plays [songs] in order, or shuffled from a random one of them. */
    fun playAll(songs: List<Song>, shuffled: Boolean, playFrom: (List<Song>, Int) -> Unit = ::playMarked) {
        if (songs.isEmpty()) return
        if (shuffled) QueueShuffle.enableForNextQueue() else QueueShuffle.disableForNextQueue()
        playFrom(songs, if (shuffled) songs.indices.random() else 0)
    }

    /** Plays songs that already say where they came from. */
    private fun playMarked(songs: List<Song>, index: Int) {
        val first = songs[index]
        val type = first.playbackSourceType
        val source = if (type == null) queueSource else QueueSource(first.playbackSource ?: first.albumName.orEmpty(), type, first.playbackSourceId)
        playFrom(songs, index, source)
    }

    /** Plays one song, with autoplay to carry on from it. */
    fun playOne(song: Song, source: QueueSource) {
        request++
        radioSeed = null
        scope.launch {
            val c = controller ?: return@launch
            c.playSongs(QueueCoordinator.buildOneOffQueue(c.timeline(), c.currentMediaItemIndex, song, source), 0)
        }
    }

    private fun MediaController.handPicked(): List<String> =
        (0 until mediaItemCount).map { getMediaItemAt(it) }.filterNot { it.fromAutoplay }.map { it.mediaId }

    /** Starts a radio from [song], without a break in the sound when it is the one playing. */
    fun startRadio(song: Song) {
        val before = controller?.handPicked() ?: return
        val mine = ++request
        scope.launch {
            val seed = song.copy(
                radioName = song.title,
                playbackSource = song.title,
                playbackSourceType = PlaybackSourceType.SHARED_LINK,
                playbackSourceId = song.videoId,
            )
            val related = loadAutoplayTracks(existing = listOf(seed), seedSong = seed, limit = RADIO_TRACKS).getOrNull().orEmpty()
            val c = controller ?: return@launch
            // Something else was played, or queued, while this was loading.
            if (mine != request || c.handPicked() != before) return@launch
            if (related.isEmpty()) return@launch toast(R.string.couldnt_load_tracks)
            c.beginRadioQueue()
            val index = c.currentMediaItemIndex
            if (index >= 0 && c.currentMediaItem?.mediaId == song.videoId) {
                c.addMediaItems(index + 1, related.map { it.toMediaItem() })
                val oldTail = index + 1 + related.size
                if (oldTail < c.mediaItemCount) c.removeMediaItems(oldTail, c.mediaItemCount)
                if (index > 0) c.removeMediaItems(0, index)
                radioSeed = song.videoId to song.title
            } else {
                radioSeed = null
                c.playSongs(listOf(seed) + related, 0)
            }
            c.commitRadioQueue()
            notify(context.getString(R.string.radio_started, song.title))
        }
    }

    /** [song] as the player names it: under its radio, when one was started from it. */
    fun named(song: Song): Song {
        val (id, title) = radioSeed?.takeIf { song.radioName == null && it.first == song.videoId } ?: return song
        return song.copy(
            radioName = title,
            playbackSource = title,
            playbackSourceType = PlaybackSourceType.SHARED_LINK,
            playbackSourceId = id,
        )
    }

    fun playNext(songs: List<Song>) = queue(songs, next = true)

    fun addToQueue(songs: List<Song>) = queue(songs, next = false)

    private fun queue(songs: List<Song>, next: Boolean) {
        if (songs.isEmpty()) return
        scope.launch {
            val c = controller ?: return@launch
            if (c.mediaItemCount == 0) return@launch playMarked(songs, 0)
            val at = QueueCoordinator.findUserQueueInsertionIndex(c.timeline(), c.currentMediaItemIndex, isNext = next)
            val current = c.currentMediaItem?.toSong()
            val queued = songs.map { song ->
                song.copy(
                    radioName = current?.radioName,
                    playbackSource = current?.playbackSource ?: queueSource.title,
                    playbackSourceType = current?.playbackSourceType ?: queueSource.type,
                    playbackSourceId = current?.playbackSourceId,
                ).asQueueEntry(QueueTier.USER_QUEUE).toMediaItem()
            }
            c.addMediaItems(at, queued)
            notify(
                if (songs.size == 1) context.getString(if (next) R.string.song_will_play_next else R.string.song_added_to_queue)
                else context.resources.getQuantityString(
                    if (next) R.plurals.songs_will_play_next else R.plurals.songs_added_to_queue, songs.size, songs.size,
                ),
            )
        }
    }

    fun playPause() {
        controller?.let { if (it.isPlaying) it.pause() else it.play() }
    }

    fun next() {
        controller?.seekToNextMediaItem()
    }

    fun previous() {
        controller?.seekToPrevious()
    }

    fun seekFraction(fraction: Float) {
        val duration = controller?.duration ?: return
        if (duration > 0) seekTo((fraction * duration).toLong())
    }

    fun seekTo(positionMs: Long) {
        val c = controller ?: return
        val last = if (c.duration > 0) (c.duration - SEEK_END_GUARD_MS).coerceAtLeast(0L) else Long.MAX_VALUE
        c.seekTo(positionMs.coerceIn(0L, last))
    }

    fun toggleShuffle() {
        controller?.toggleShuffle()
    }

    fun toggleAutoplay() {
        controller?.toggleAutoplay()
    }

    fun cycleRepeat() {
        val c = controller ?: return
        val mode = when (c.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        AppSettings.setRepeatMode(mode)
        c.repeatMode = mode
    }

    fun jumpTo(index: Int) {
        val c = controller ?: return
        val played = player.queue.getOrNull(index)?.takeIf { index < c.currentMediaItemIndex }
        scope.launch {
            // A song already heard comes back as a new entry, so what is queued stays queued.
            if (played == null || !c.replayFromHistory(index, played)) c.seekTo(index, 0L)
            c.play()
        }
    }

    fun move(from: Int, to: Int) {
        controller?.moveMediaItem(from, to)
    }

    fun remove(index: Int) {
        val c = controller ?: return
        val song = player.queue.getOrNull(index) ?: return
        scope.launch { c.removeQueueItemWithUndo(index, song) }
    }

    fun clearQueue() {
        val c = controller ?: return
        scope.launch { c.clearUserQueueWithUndo() }
    }

    fun undoQueueEdit(token: String) {
        val c = controller ?: return
        scope.launch { c.undoQueueEdit(token) }
    }

    private fun toast(@StringRes message: Int) = Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}
