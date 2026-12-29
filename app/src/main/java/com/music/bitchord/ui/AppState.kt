package com.music.bitchord.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.music.bitchord.R
import com.music.bitchord.auth.WebSessionMode
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.innertube.InnertubeParser
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.UserPlaylist
import com.music.bitchord.download.Downloads
import com.music.bitchord.playback.QueueSource
import com.music.bitchord.ui.components.BrowseTarget
import com.music.bitchord.ui.components.Notice
import com.music.bitchord.ui.navigation.AppRoute
import com.music.bitchord.ui.player.LyricsVideoExportRequest
import com.music.bitchord.ui.player.PlayerPage
import com.music.bitchord.ui.player.PlayerSheetState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

const val TAB_HOME = 0
const val TAB_SEARCH = 1
const val TAB_LIBRARY = 2

/** A panel raised over the page or the player. There is one at a time: opening another replaces it. */
sealed interface Sheet {
    /**
     * @param playing opened from the player, for the song playing there.
     * @param inQueue opened from the player's queue.
     */
    class SongMenu(
        val song: Song,
        val playing: Boolean = false,
        val inQueue: Boolean = false,
        val inHistory: Boolean = false,
    ) : Sheet
    class SongInfo(val song: Song) : Sheet
    class BrowseMenu(val target: BrowseTarget) : Sheet

    /** The account's playlists, to put [songs] in. */
    class AddToPlaylist(val songs: List<Song>) : Sheet
    class NewPlaylist(val songs: List<Song> = emptyList()) : Sheet

    /** The playlists kept on this phone, which take the phone's own files. */
    class AddToDevicePlaylist(val song: Song) : Sheet
    class NewDevicePlaylist(val song: Song? = null) : Sheet

    class SongSort(val browseId: String, val numbered: Boolean) : Sheet
    class FolderSort(val browseId: String) : Sheet
    data object LibrarySort : Sheet
    data object SleepTimer : Sheet
    data object Accounts : Sheet
    data object AppLanguage : Sheet
    data object TranslationLanguage : Sheet
    data object Update : Sheet
    class LyricsVideo(val request: LyricsVideoExportRequest) : Sheet
}

/** A playlist whose songs are being put in another order, in place of its own page. */
@Stable
class Reorder(val playlist: UserPlaylist) {
    var entries by mutableStateOf<UiState<List<Song>>>(UiState.Loading)
    var saving by mutableStateOf(false)
}

/** What is on screen besides the pages themselves, and the ways to move between them. */
@Stable
class AppState(
    private val context: Context,
    private val scope: CoroutineScope,
    val viewModel: MainViewModel,
    val downloads: DownloadActions,
    val player: PlayerSheetState,
    selectedTab: MutableIntState,
) {
    val navigator get() = viewModel.navigator
    val playback = PlaybackActions(context, scope, ::notify)

    var tab by selectedTab
        private set
    var sheet by mutableStateOf<Sheet?>(null)
    var notice by mutableStateOf<Notice?>(null)
    var playerPage by mutableStateOf(PlayerPage.COVER)
    var webSession by mutableStateOf<WebSessionMode?>(null)
    var searchFocusRequested by mutableStateOf(false)
    var reorder by mutableStateOf<Reorder?>(null)

    /** Says [message] at the foot of the page, or over the player when that covers it. */
    fun notify(message: String) {
        if (player.isOpen) Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        else notice = Notice((notice?.id ?: 0) + 1, message)
    }

    fun notify(@StringRes message: Int) = notify(context.getString(message))

    /** Leaves every open page for the bare [index] tab. */
    fun openTab(index: Int) {
        navigator.clear()
        tab = index
    }

    /** One step back. False on Home itself, where there is nowhere to go. */
    fun back(): Boolean {
        if (navigator.pop()) return true
        if (tab == TAB_HOME) return false
        tab = TAB_HOME
        return true
    }

    fun openHistory() {
        navigator.push(AppRoute.History)
        viewModel.loadHistory()
    }

    fun openAccounts() {
        viewModel.loadChannels()
        sheet = Sheet.Accounts
    }

    fun openItem(item: ShelfItem) {
        val id = item.browseId ?: return
        viewModel.openDetail(id, item.title, item.subtitle, item.thumbnailUrl)
    }

    /** Opens what a shelf's card stands for: plays a song, opens anything else. */
    fun openOrPlay(item: ShelfItem, source: QueueSource) {
        val song = item.song()
        if (song != null) playback.playOne(song, source) else openItem(item)
    }

    fun openAlbum(id: String, song: Song) {
        player.close()
        viewModel.openDetail(id, song.albumName ?: song.title, song.artist, song.thumbnailUrl, BrowseType.ALBUM)
    }

    /** @param id looked up by [name] when the song came without it. */
    fun openArtist(id: String?, name: String) {
        player.close()
        scope.launch {
            val page = id ?: YtMusicRepository.findArtistPageId(name).getOrNull()
            if (page == null) notify(context.getString(R.string.couldnt_find, name))
            else viewModel.openDetail(page, name, context.getString(R.string.artist), null, BrowseType.ARTIST)
        }
    }

    /** Goes back to where [song] was played from. */
    fun openSource(song: Song) {
        val id = song.playbackSourceId
        player.close()
        when (song.playbackSourceType) {
            PlaybackSourceType.BROWSE -> if (id != null) {
                navigator.clear()
                viewModel.openDetail(id, song.playbackSource ?: song.albumName.orEmpty())
            }
            PlaybackSourceType.HOME -> openTab(TAB_HOME)
            PlaybackSourceType.SEARCH, PlaybackSourceType.EXPLORE -> openTab(TAB_SEARCH)
            PlaybackSourceType.HISTORY -> {
                navigator.clear()
                openHistory()
            }
            PlaybackSourceType.SHARED_LINK -> if (id != null) {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(songUrl(id))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PlaybackSourceType.QUEUE, null -> Unit
        }
    }

    fun openSongMenu(song: Song) {
        sheet = Sheet.SongMenu(song)
    }

    /** The menu of a card: the song's, the page's, or none for an artist. */
    fun openMenu(item: ShelfItem) {
        val song = item.song()
        val id = item.browseId
        if (song != null) return openSongMenu(song)
        if (id == null) return
        val type = viewModel.browseTypeOf(id)
        if (type != BrowseType.ARTIST) openBrowseMenu(BrowseTarget(id, item.title, item.subtitle, item.thumbnailUrl, type))
    }

    fun openBrowseMenu(target: BrowseTarget) {
        val record = target.browseId?.let { Downloads.recordIdOf(it) ?: it }?.takeIf { it in Downloads.collections.value }
        sheet = Sheet.BrowseMenu(if (target.downloadId == null) target.copy(downloadId = record) else target)
    }

    fun startReorder(playlist: UserPlaylist) {
        val mine = Reorder(playlist)
        viewModel.openDetail(playlist.browseId, playlist.title, playlist.subtitle, playlist.thumbnailUrl, BrowseType.PLAYLIST)
        reorder = mine
        viewModel.loadPlaylistEntries(playlist) { result ->
            mine.entries = result.fold({ UiState.Success(it) }, { UiState.Error(context.getString(R.string.failed)) })
        }
    }

    fun saveReorder(edit: Reorder, songs: List<Song>) {
        val original = (edit.entries as? UiState.Success)?.data ?: return
        edit.saving = true
        viewModel.reorderPlaylist(edit.playlist, original, songs) { saved ->
            edit.saving = false
            notify(if (saved) R.string.playlist_reordered else R.string.reorder_failed)
            if (saved && reorder === edit) reorder = null
        }
    }

    fun share(url: String, title: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url)
        context.startActivity(Intent.createChooser(send, title).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

internal fun songUrl(videoId: String) = "https://music.youtube.com/watch?v=$videoId"

/** The song a card stands for, or null when it stands for a page. */
internal fun ShelfItem.song(): Song? = videoId?.let {
    Song(it, title, InnertubeParser.artistFromSubtitle(subtitle), thumbnailUrl, isVideo = isVideo)
}
