package com.music.bitchord.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import com.music.bitchord.data.LocalGroup
import com.music.bitchord.data.LocalGroups
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.model.playingRowMatcher
import com.music.bitchord.data.settings.LocalMusicSort
import com.music.bitchord.download.DownloadedCollection
import com.music.bitchord.ui.components.ChoiceBar
import com.music.bitchord.ui.components.MediaRow
import com.music.bitchord.ui.components.MessageState
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.PANE_GUTTER
import com.music.bitchord.ui.components.PanePart
import com.music.bitchord.ui.components.SheetRow
import com.music.bitchord.ui.components.SongRow
import com.music.bitchord.ui.components.paneSlice
import com.music.bitchord.ui.icons.AppIcons

/**
 * What the downloads page and the phone's own music page have over an album's:
 * tabs to look at the same files by, and on downloads, a way to pick several.
 */
class LocalFolder(
    val state: LocalFolderState,
    val sort: LocalMusicSort,
    val tabs: List<LocalFolderTab>,
    val onOpenGroup: (LocalGroup) -> Unit,
    val onGroupMenu: (LocalGroup) -> Unit,
    /** Whole albums and playlists saved here, which keep their own name and order. */
    val collections: List<DownloadedCollection> = emptyList(),
    val playlists: List<LocalGroup> = emptyList(),
    val onNewPlaylist: (() -> Unit)? = null,
    /** Deletes the picked files. Null where nothing can be picked. */
    val onDelete: ((List<Song>) -> Unit)? = null,
)

enum class LocalFolderTab {
    SONGS,
    ARTISTS,
    ALBUMS,
    PLAYLISTS,
    FOLDERS,
    ;

    companion object {
        val DOWNLOADS = listOf(SONGS, ARTISTS, ALBUMS)
        val DEVICE = entries.toList()
    }
}

/** Which tab a folder is on and what is picked in it. */
@Stable
class LocalFolderState(tab: LocalFolderTab = LocalFolderTab.SONGS) {
    var tab by mutableStateOf(tab)
    var selectedIds by mutableStateOf<Set<String>>(emptySet())
        private set
    private var selectedGroups by mutableStateOf<Set<String>>(emptySet())

    val selecting: Boolean get() = selectedIds.isNotEmpty()

    operator fun contains(group: LocalGroup) = group.browseId in selectedGroups

    fun toggle(song: Song) {
        selectedIds = if (song.videoId in selectedIds) selectedIds - song.videoId else selectedIds + song.videoId
    }

    fun toggle(group: LocalGroup) {
        val ids = group.songs.mapTo(HashSet()) { it.videoId }
        if (group in this) {
            selectedGroups -= group.browseId
            selectedIds -= ids
        } else {
            selectedGroups += group.browseId
            selectedIds += ids
        }
    }

    fun selectAll(songs: List<Song>) {
        selectedIds = songs.mapTo(linkedSetOf()) { it.videoId }
    }

    fun clear() {
        selectedIds = emptySet()
        selectedGroups = emptySet()
    }

    companion object {
        /** Coming back from an artist or album lands on the tab it was opened from. */
        val Saver: Saver<LocalFolderState, String> = Saver({ it.tab.name }, { LocalFolderState(LocalFolderTab.valueOf(it)) })
    }
}

@Composable
internal fun rememberLocalFolderGroups(browseId: String, folder: LocalFolder, songs: List<Song>, query: String): List<LocalGroup> {
    val tab = folder.state.tab
    return remember(browseId, tab, songs, folder.collections, folder.playlists, query) {
        when (tab) {
            LocalFolderTab.SONGS -> emptyList()
            LocalFolderTab.ARTISTS -> LocalGroups.artistsOf(browseId, songs)
            LocalFolderTab.ALBUMS -> LocalGroups.albumsOf(browseId, songs, folder.collections)
            LocalFolderTab.PLAYLISTS -> folder.playlists
            LocalFolderTab.FOLDERS -> LocalGroups.foldersOf(browseId, songs)
        }.filter { it.title.contains(query.trim(), ignoreCase = true) || it.subtitle.contains(query.trim(), ignoreCase = true) }
    }
}

/** @param songs what to list on the songs tab, already sorted and searched. */
internal fun LazyListScope.localFolderItems(
    folder: LocalFolder,
    songs: List<Song>,
    groups: List<LocalGroup>,
    query: String,
    currentSong: Song?,
    isPlaying: Boolean,
    onSongClick: (List<Song>, Int) -> Unit,
    onSongMenu: (Song) -> Unit,
    onSongSwipe: (Song) -> Unit,
) {
    val state = folder.state
    val pickable = folder.onDelete != null
    item(key = "tabs") {
        ChoiceBar(
            folder.tabs.map { stringResource(it.label) },
            folder.tabs.indexOf(state.tab),
            { state.tab = folder.tabs[it] },
            Modifier.padding(horizontal = PAGE_GUTTER).padding(bottom = 10.dp),
        )
    }
    if (state.tab == LocalFolderTab.PLAYLISTS && query.isBlank() && folder.onNewPlaylist != null) {
        item(key = "new-playlist") { SheetRow(stringResource(R.string.new_playlist), folder.onNewPlaylist, icon = AppIcons.Add) }
    }
    if (if (state.tab == LocalFolderTab.SONGS) songs.isEmpty() else groups.isEmpty()) {
        item(key = "empty") {
            MessageState(
                when {
                    query.isNotBlank() -> stringResource(R.string.nothing_matches, query)
                    state.tab == LocalFolderTab.ALBUMS -> stringResource(R.string.no_local_albums)
                    state.tab == LocalFolderTab.FOLDERS -> stringResource(R.string.no_local_folders)
                    else -> stringResource(R.string.no_tracks_here)
                },
            )
        }
        return
    }
    if (state.tab == LocalFolderTab.SONGS) {
        val isCurrent = playingRowMatcher(songs, currentSong)
        itemsIndexed(songs, key = { index, song -> "${song.videoId}-$index" }) { index, song ->
            SongRow(
                song,
                onClick = { if (state.selecting) state.toggle(song) else onSongClick(songs, index) },
                onLongPress = { if (pickable) state.toggle(song) else onSongMenu(song) },
                onMore = { onSongMenu(song) },
                onSwipeToQueue = { onSongSwipe(song) },
                showDownloaded = false,
                isCurrent = isCurrent(song),
                isPlaying = isPlaying && isCurrent(song),
                selected = song.videoId in state.selectedIds,
                pane = PanePart.of(index, songs.size),
            )
        }
    } else {
        itemsIndexed(groups, key = { _, group -> group.browseId }) { index, group ->
            // An artist or a folder is a way in, not a thing that was saved.
            val whole = group.type != BrowseType.OTHER
            MediaRow(
                title = group.title,
                subtitle = group.caption(),
                thumbnailUrl = (group.thumbnailUrl ?: group.songs.firstNotNullOfOrNull { it.thumbnailUrl }.takeIf { !whole && !LocalGroups.isDirectory(group.browseId) }).artworkAt(ROW_ART_PX),
                onClick = { if (state.selecting && whole) state.toggle(group) else folder.onOpenGroup(group) },
                onLongPress = { if (pickable && whole) state.toggle(group) else folder.onGroupMenu(group) },
                onMore = { folder.onGroupMenu(group) },
                selected = group in state,
                modifier = Modifier.paneSlice(PanePart.of(index, groups.size)),
                gutter = PANE_GUTTER,
                coverShape = if (LocalGroups.isArtist(group.browseId)) CircleShape else MaterialTheme.shapes.small,
                coverIcon = pageIcon(group.browseId, group.type),
            )
        }
    }
}

private val LocalFolderTab.label: Int
    get() = when (this) {
        LocalFolderTab.SONGS -> R.string.songs
        LocalFolderTab.ARTISTS -> R.string.artists
        LocalFolderTab.ALBUMS -> R.string.albums
        LocalFolderTab.PLAYLISTS -> R.string.playlists
        LocalFolderTab.FOLDERS -> R.string.folders
    }

@Composable
private fun LocalGroup.caption(): String {
    val count = pluralStringResource(R.plurals.song_count_plural, songs.size, songs.size)
    val named = subtitle.takeIf { it.isNotBlank() && it != title && !LocalGroups.isArtist(browseId) }
    return listOfNotNull(named, count).joinToString(" · ")
}

/** What stands in for the cover of a page that has none. */
internal fun pageIcon(browseId: String, type: BrowseType): ImageVector = when {
    LocalGroups.isArtist(browseId) || type == BrowseType.ARTIST -> AppIcons.Artist
    OfflinePlaylists.isLikedPage(browseId) -> AppIcons.HeartFilled
    LocalGroups.isDirectory(browseId) -> AppIcons.Folder
    type == BrowseType.ALBUM -> AppIcons.Album
    type == BrowseType.PLAYLIST -> AppIcons.Queue
    else -> AppIcons.MusicNote
}

/** Stands in for the title bar while files are being picked. */
@Composable
internal fun SelectionBar(folder: LocalFolder, songs: List<Song>) {
    val state = folder.state
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.primaryContainer)
            .statusBarsPadding()
            .heightIn(min = 64.dp)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(state::clear) { Icon(AppIcons.Close, contentDescription = stringResource(R.string.cancel)) }
        Text(
            "${state.selectedIds.size} ${stringResource(R.string.selected)}",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.weight(1f).padding(start = 4.dp),
        )
        TextButton({ state.selectAll(songs) }) { Text(stringResource(R.string.select_all)) }
        folder.onDelete?.let { delete ->
            IconButton({
                delete(songs.filter { it.videoId in state.selectedIds })
                state.clear()
            }) {
                Icon(AppIcons.Trash, contentDescription = stringResource(R.string.delete), tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}
