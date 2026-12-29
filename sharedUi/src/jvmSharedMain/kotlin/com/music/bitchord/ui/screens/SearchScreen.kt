package com.music.bitchord.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.BrowseItem
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.EntityType
import com.music.bitchord.data.model.MoodGenre
import com.music.bitchord.data.model.MoodGenreSection
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchHistoryEntity
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.model.playingRowMatcher
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.albums
import com.music.bitchord.sharedui.resources.artists
import com.music.bitchord.sharedui.resources.clear
import com.music.bitchord.sharedui.resources.library
import com.music.bitchord.sharedui.resources.more
import com.music.bitchord.sharedui.resources.on_device
import com.music.bitchord.sharedui.resources.playlists
import com.music.bitchord.sharedui.resources.recent_search_edit
import com.music.bitchord.sharedui.resources.recent_search_remove
import com.music.bitchord.sharedui.resources.recent_searches
import com.music.bitchord.sharedui.resources.search_all
import com.music.bitchord.sharedui.resources.search_hint
import com.music.bitchord.sharedui.resources.search_library_empty
import com.music.bitchord.sharedui.resources.search_library_hint
import com.music.bitchord.sharedui.resources.search_library_no_results
import com.music.bitchord.sharedui.resources.songs
import com.music.bitchord.sharedui.resources.top_result
import com.music.bitchord.sharedui.resources.videos
import com.music.bitchord.ui.components.ChoiceBar
import com.music.bitchord.ui.components.MediaRow
import com.music.bitchord.ui.components.MessageState
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.SearchField
import com.music.bitchord.ui.components.SectionHeader
import com.music.bitchord.ui.components.SongRow
import com.music.bitchord.ui.components.cardText
import com.music.bitchord.ui.components.songListSkeleton
import com.music.bitchord.ui.icons.AppIcons
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** What the search page is showing. */
class SearchUi(
    val query: String,
    val filter: SearchFilter,
    /** Null until something is searched for. */
    val results: UiState<List<SearchResult>>?,
    val loadingMore: Boolean,
    val suggestions: List<String>,
    val quickResults: List<SearchResult>,
    val history: List<SearchHistoryEntity>,
    val moods: UiState<List<MoodGenreSection>>,
    /** Whether the phone's own files are searched instead of YouTube Music. */
    val onDevice: Boolean,
    val deviceResults: UiState<List<Song>>?,
)

class SearchActions(
    val changeQuery: (String) -> Unit,
    val submit: () -> Unit,
    val search: (String) -> Unit,
    val changeFilter: (SearchFilter) -> Unit,
    val searchDevice: (Boolean) -> Unit,
    val loadMore: () -> Unit,
    val playSong: (Song) -> Unit,
    val playDeviceSong: (List<Song>, Int) -> Unit,
    val openSongMenu: (Song) -> Unit,
    val queueSong: (Song) -> Unit,
    val openItem: (BrowseItem) -> Unit,
    val openItemMenu: (BrowseItem) -> Unit,
    val openHistory: (SearchHistoryEntity) -> Unit,
    val removeHistory: (String) -> Unit,
    val clearHistory: () -> Unit,
    val openMood: (MoodGenre) -> Unit,
)

/**
 * One field over one list: recent searches and moods while it is empty,
 * completions while it is being typed in, results once it is submitted.
 */
@Composable
fun SearchScreen(
    ui: SearchUi,
    actions: SearchActions,
    currentSong: Song?,
    isPlaying: Boolean,
    listState: LazyListState,
    /** Bumped for each new search, so its results open at their top. */
    scrollReset: Int,
    focusRequested: Boolean,
    onFocusHandled: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val field = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    LaunchedEffect(focusRequested) {
        if (!focusRequested) return@LaunchedEffect
        field.requestFocus()
        keyboard?.show()
        onFocusHandled()
    }
    LaunchedEffect(scrollReset) { if (scrollReset > 0) listState.scrollToItem(0) }
    val typing = ui.suggestions.isNotEmpty() && !ui.onDevice
    LoadMoreAtEnd(listState, ui.results is UiState.Success && !ui.onDevice && !ui.loadingMore && !typing, actions.loadMore)

    Column(modifier.fillMaxSize().statusBarsPadding()) {
        SearchField(
            query = ui.query,
            onQueryChange = actions.changeQuery,
            placeholder = stringResource(if (ui.onDevice) Res.string.search_library_hint else Res.string.search_hint),
            modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 8.dp),
            focusRequester = field,
            onSubmit = actions.submit,
        )
        if (ui.query.isEmpty()) {
            ChoiceBar(
                options = listOf("YouTube Music", stringResource(Res.string.on_device)),
                selected = if (ui.onDevice) 1 else 0,
                onSelect = { actions.searchDevice(it == 1) },
                modifier = Modifier.padding(horizontal = PAGE_GUTTER).padding(bottom = 4.dp),
            )
        } else if (ui.results != null && !typing && !ui.onDevice) {
            // Left up over an empty or a failed answer too: it is the way out of one.
            FilterRow(ui.filter, actions.changeFilter)
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), listState, contentPadding) {
            when {
                ui.onDevice -> deviceResults(ui, actions, currentSong, isPlaying)
                typing -> {
                    // The first is what was typed, already in the field above.
                    items(ui.suggestions.drop(1).take(4), key = { "suggest:$it" }) { term ->
                        SuggestionRow(
                            term = term,
                            onFill = { actions.changeQuery(term) },
                            onClick = {
                                actions.search(term)
                                focus.clearFocus()
                            },
                        )
                    }
                    results(ui.quickResults, "quick", actions, currentSong, isPlaying)
                }
                ui.results == null -> {
                    history(ui.history, actions)
                    moodTiles(ui.moods, actions.openMood)
                }
                ui.results is UiState.Loading -> songListSkeleton()
                ui.results is UiState.Error -> item { MessageState(ui.results.message) }
                ui.results is UiState.Success -> {
                    sections(ui.results.data, ui.filter).forEach { section ->
                        section.title?.let { title -> item(key = "section:${title.key}") { SectionHeader(stringResource(title)) } }
                        results(section.rows, section.title?.key ?: "all", actions, currentSong, isPlaying)
                    }
                    if (ui.loadingMore) songListSkeleton(count = 3)
                }
            }
        }
    }
}

private val SearchFilter.title: StringResource
    get() = when (this) {
        SearchFilter.ALL -> Res.string.search_all
        SearchFilter.SONGS -> Res.string.songs
        SearchFilter.VIDEOS -> Res.string.videos
        SearchFilter.ALBUMS -> Res.string.albums
        SearchFilter.ARTISTS -> Res.string.artists
        SearchFilter.PLAYLISTS -> Res.string.playlists
        SearchFilter.LIBRARY -> Res.string.library
    }

@Composable
private fun FilterRow(selected: SearchFilter, onSelect: (SearchFilter) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = PAGE_GUTTER), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(SearchFilter.entries) { filter ->
            FilterChip(
                selected = filter == selected,
                onClick = { onSelect(filter) },
                label = { Text(stringResource(filter.title)) },
                shape = MaterialTheme.shapes.small,
                border = null,
                colors = FilterChipDefaults.filterChipColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        }
    }
}

private class SearchSection(val title: StringResource?, val rows: List<SearchResult>)

/** An unfiltered search answers with every kind at once, so it is sorted into kinds. */
private fun sections(rows: List<SearchResult>, filter: SearchFilter): List<SearchSection> {
    if (filter != SearchFilter.ALL) return listOf(SearchSection(null, rows))
    fun browse(type: BrowseType) = rows.filter { it is SearchResult.Browse && it.item.type == type }
    return listOf(
        SearchSection(Res.string.top_result, rows.filterIsInstance<SearchResult.TopTrack>().take(1)),
        SearchSection(Res.string.songs, rows.filterIsInstance<SearchResult.Track>()),
        SearchSection(Res.string.artists, browse(BrowseType.ARTIST)),
        SearchSection(Res.string.albums, browse(BrowseType.ALBUM)),
        SearchSection(Res.string.playlists, browse(BrowseType.PLAYLIST)),
        SearchSection(Res.string.more, browse(BrowseType.OTHER)),
    ).filter { it.rows.isNotEmpty() }
}

private val SearchResult.song: Song?
    get() = when (this) {
        is SearchResult.TopTrack -> song
        is SearchResult.Track -> song
        is SearchResult.Browse -> null
    }

private fun LazyListScope.results(
    rows: List<SearchResult>,
    keyPrefix: String,
    actions: SearchActions,
    currentSong: Song?,
    isPlaying: Boolean,
) {
    val isCurrent = playingRowMatcher(rows.mapNotNull { it.song }, currentSong)
    itemsIndexed(rows, key = { index, row -> "$keyPrefix:$index:${row.song?.videoId ?: (row as SearchResult.Browse).item.browseId}" }) { _, row ->
        val song = row.song
        if (song != null) {
            SongRow(
                song = song,
                onClick = { actions.playSong(song) },
                onLongPress = { actions.openSongMenu(song) },
                onSwipeToQueue = { actions.queueSong(song) },
                isCurrent = isCurrent(song),
                isPlaying = isPlaying && isCurrent(song),
            )
        } else {
            val item = (row as SearchResult.Browse).item
            val artist = item.type == BrowseType.ARTIST
            MediaRow(
                title = item.title,
                subtitle = cardText(item.subtitle),
                thumbnailUrl = item.thumbnailUrl.artworkAt(ROW_ART_PX),
                onClick = { actions.openItem(item) },
                onLongPress = { actions.openItemMenu(item) }.takeIf { !artist },
                onMore = { actions.openItemMenu(item) }.takeIf { !artist },
                coverShape = if (artist) CircleShape else MaterialTheme.shapes.small,
            )
        }
    }
}

private fun LazyListScope.deviceResults(ui: SearchUi, actions: SearchActions, currentSong: Song?, isPlaying: Boolean) {
    when (val results = ui.deviceResults) {
        null -> item { MessageState(stringResource(Res.string.search_library_empty)) }
        UiState.Loading -> songListSkeleton()
        is UiState.Error -> item { MessageState(results.message) }
        is UiState.Success -> {
            val songs = results.data
            if (songs.isEmpty()) item { MessageState(stringResource(Res.string.search_library_no_results, ui.query.trim())) }
            val isCurrent = playingRowMatcher(songs, currentSong)
            itemsIndexed(songs, key = { index, song -> "device:$index:${song.videoId}" }) { index, song ->
                SongRow(
                    song = song,
                    onClick = { actions.playDeviceSong(songs, index) },
                    onLongPress = { actions.openSongMenu(song) },
                    onSwipeToQueue = { actions.queueSong(song) },
                    isCurrent = isCurrent(song),
                    isPlaying = isPlaying && isCurrent(song),
                )
            }
        }
    }
}

@Composable
private fun SuggestionRow(term: String, onFill: () -> Unit, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 48.dp).padding(start = PAGE_GUTTER, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(AppIcons.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Text(
            term,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
        )
        IconButton(onClick = onFill) {
            Icon(
                AppIcons.FillIn,
                contentDescription = stringResource(Res.string.recent_search_edit, term),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                // Up to the start of the field, whichever side that is.
                modifier = Modifier.size(18.dp).scale(if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f, 1f),
            )
        }
    }
}

private fun LazyListScope.history(history: List<SearchHistoryEntity>, actions: SearchActions) {
    if (history.isEmpty()) return
    item(key = "history") {
        Row(Modifier.padding(end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            SectionHeader(stringResource(Res.string.recent_searches), Modifier.weight(1f))
            TextButton(onClick = actions.clearHistory) { Text(stringResource(Res.string.clear)) }
        }
    }
    items(history, key = { "history:${it.id}" }) { entry ->
        MediaRow(
            title = entry.title,
            subtitle = cardText(entry.subtitle),
            thumbnailUrl = entry.artworkUrl.artworkAt(ROW_ART_PX),
            onClick = { actions.openHistory(entry) },
            coverShape = if (entry.entityType == EntityType.ARTIST) CircleShape else MaterialTheme.shapes.small,
            trailing = {
                IconButton(onClick = { actions.removeHistory(entry.id) }) {
                    Icon(
                        AppIcons.Close,
                        contentDescription = stringResource(Res.string.recent_search_remove, entry.title),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            },
        )
    }
}
