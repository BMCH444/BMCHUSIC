package com.music.bitchord.ui.screens

import com.music.bitchord.ui.components.BackButton
import androidx.compose.foundation.layout.Box
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import com.music.bitchord.data.LocalGroups
import com.music.bitchord.data.matchesSearch
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.DetailPage
import com.music.bitchord.data.model.HEADER_ART_PX
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.data.model.playingRowMatcher
import com.music.bitchord.data.settings.SongSort
import com.music.bitchord.data.sortedForLibrary
import com.music.bitchord.data.useTrackTags
import com.music.bitchord.ui.components.Cover
import com.music.bitchord.ui.components.GlassButton
import com.music.bitchord.ui.components.MessageState
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.PANE_GUTTER
import com.music.bitchord.ui.components.PANE_MARGIN
import com.music.bitchord.ui.components.PanePart
import com.music.bitchord.ui.components.PlayButton
import com.music.bitchord.ui.components.SearchField
import com.music.bitchord.ui.components.SectionHeader
import com.music.bitchord.ui.components.Shelf
import com.music.bitchord.ui.components.SongRow
import com.music.bitchord.ui.components.cardText
import com.music.bitchord.ui.components.faded
import com.music.bitchord.ui.components.meltingAway
import com.music.bitchord.ui.components.rememberCoverLight
import com.music.bitchord.ui.components.songListSkeleton
import com.music.bitchord.ui.components.trackColumnWidth
import com.music.bitchord.ui.icons.AppIcons
import com.music.bitchord.ui.theme.PageLight
import com.music.bitchord.ui.theme.glass
import com.music.bitchord.ui.theme.pageLight
import java.util.Locale

/** Everything an album, playlist, artist or phone folder page can ask for. A null action has no button. */
class DetailActions(
    val back: () -> Unit,
    val playSong: (List<Song>, Int) -> Unit,
    val openSongMenu: (Song) -> Unit,
    val queueSong: (Song) -> Unit,
    val play: (List<Song>) -> Unit,
    val shuffle: (List<Song>) -> Unit,
    val openItem: (ShelfItem) -> Unit,
    val openItemMenu: (ShelfItem) -> Unit,
    val showAll: (HomeShelf) -> Unit,
    val openArtist: (id: String, name: String) -> Unit,
    val addSuggested: (Song) -> Unit,
    val toggleLibrary: (() -> Unit)? = null,
    val toggleSubscription: (() -> Unit)? = null,
    val sort: (() -> Unit)? = null,
    val share: (() -> Unit)? = null,
    /** Opens the page's own menu over its songs, in the order they are shown. */
    val more: ((List<Song>) -> Unit)? = null,
)

/**
 * One album, playlist, artist or phone folder: who it is, then what is in it.
 *
 * @param folder set for the two phone folders, which are looked at by tabs.
 */
@Composable
fun DetailScreen(
    page: DetailPage,
    actions: DetailActions,
    listState: LazyListState,
    songSort: SongSort,
    currentSong: Song?,
    isPlaying: Boolean,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    folder: LocalFolder? = null,
    extraActions: @Composable RowScope.() -> Unit = {},
) {
    val isArtist = page.type == BrowseType.ARTIST
    val loaded = (page.songs as? UiState.Success)?.data.orEmpty()
    val folderSort = folder?.sort
    val songs = remember(loaded, songSort, folderSort) {
        if (folderSort != null) loaded.sortedForLibrary(folderSort) else loaded.sortedForDetail(songSort)
    }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val field = remember { FocusRequester() }
    fun closeSearch() {
        searching = false
        query = ""
    }
    BackHandler(searching) { closeSearch() }
    BackHandler(folder?.state?.selecting == true) { folder?.state?.clear() }
    val matches = remember(songs, query) { songs.matching(query) }
    val shown = remember(matches) { matches.map { it.value } }
    val groups = folder?.let { rememberLocalFolderGroups(page.browseId, it, loaded, query) }.orEmpty()
    // The page opens on its cover, with the bar over it; a phone folder has none, and a search has no use for it.
    val onCover = folder == null && !searching
    var coverHeight by remember { mutableIntStateOf(0) }
    val pastCover by remember(listState) {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > coverHeight * 0.8f }
    }
    val cover = page.thumbnailUrl ?: loaded.firstOrNull()?.thumbnailUrl
    val light = rememberCoverLight(cover.artworkAt(ROW_ART_PX).takeIf { folder == null })
    val bar: @Composable () -> Unit = {
        if (folder != null && folder.state.selecting) {
            SelectionBar(folder, songs)
        } else {
            DetailBar(page, songs, actions, titled = !onCover || pastCover, floating = onCover, light, searching, { if (searching) closeSearch() else searching = true }, extraActions)
        }
    }

    Box(modifier.fillMaxSize().pageLight(light)) {
        Column(Modifier.fillMaxSize()) {
            if (!onCover) bar()
            if (searching) {
                SearchField(
                    query,
                    { query = it },
                    stringResource(R.string.search_this_list),
                    Modifier.padding(horizontal = PAGE_GUTTER).padding(bottom = 8.dp),
                    focusRequester = field,
                )
                LaunchedEffect(Unit) { field.requestFocus() }
            }
            LazyColumn(Modifier.fillMaxSize(), listState, contentPadding) {
                if (!searching) {
                    item(key = "header") {
                        if (folder != null) PlayButtons(songs, actions, Modifier.padding(horizontal = PAGE_GUTTER).padding(bottom = 12.dp))
                        else DetailHeader(page, cover, songs, actions, light().page) { coverHeight = it }
                    }
                    if (!isArtist) aboutItem(page)
                }
                when (val state = page.songs) {
                    is UiState.Loading -> songListSkeleton()
                    is UiState.Error -> item(key = "error") { MessageState(state.message) }
                    is UiState.Success -> when {
                        folder != null -> localFolderItems(
                            folder, shown, groups, query, currentSong, isPlaying,
                            actions.playSong, actions.openSongMenu, actions.queueSong,
                        )
                        isArtist -> if (songs.isNotEmpty()) item(key = "top-songs") { TopSongs(songs.take(MAX_TOP_SONGS), currentSong, isPlaying, actions) }
                        else -> songItems(page, loaded, matches, query, currentSong, isPlaying, actions)
                    }
                }
                suggestedItems(page.suggestedSongs.matching(query).map { it.value }, currentSong, isPlaying, actions)
                if (!searching) {
                    items(page.sections) { shelf ->
                        Shelf(
                            shelf.copy(items = shelf.items.take(SECTION_PREVIEW)),
                            onItemClick = actions.openItem,
                            onItemLongPress = actions.openItemMenu,
                            modifier = Modifier.padding(top = 8.dp),
                            currentSong = currentSong,
                            isPlaying = isPlaying,
                            onShowAll = { actions.showAll(shelf) }.takeIf { shelf.items.size > SECTION_PREVIEW },
                        )
                    }
                    if (isArtist) aboutItem(page)
                }
            }
        }
        if (onCover) bar()
    }
}

private const val MAX_TOP_SONGS = 20
private const val SONGS_PER_COLUMN = 4
private const val SECTION_PREVIEW = 8

/** The bar over the page: its buttons on small panes while they are over the cover, on the page's own colour after. */
@Composable
private fun DetailBar(
    page: DetailPage,
    songs: List<Song>,
    actions: DetailActions,
    titled: Boolean,
    floating: Boolean,
    light: () -> PageLight,
    searching: Boolean,
    onSearch: () -> Unit,
    extraActions: @Composable RowScope.() -> Unit,
) {
    val solid by animateFloatAsState(if (titled) 1f else 0f, label = "detailBar")
    val pill = if (titled) Modifier else Modifier.clip(CircleShape).drawBehind { drawRect(light().page, alpha = 0.55f) }
    Row(
        Modifier
            .fillMaxWidth()
            .drawBehind { if (floating) drawRect(light().page, alpha = 0.96f * solid) }
            .statusBarsPadding()
            .heightIn(min = 60.dp)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BackButton(actions.back, pill)
        Text(
            page.title,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 6.dp).faded(solid),
        )
        Row(pill, verticalAlignment = Alignment.CenterVertically) {
            if (page.type != BrowseType.ARTIST && songs.isNotEmpty()) {
                IconButton(onSearch) {
                    Icon(
                        if (searching) AppIcons.Close else AppIcons.Search,
                        contentDescription = stringResource(if (searching) R.string.close_search else R.string.search_this_list),
                    )
                }
            }
            actions.sort?.takeIf { songs.size > 1 }?.let {
                IconButton(it) { Icon(AppIcons.Sort, contentDescription = stringResource(R.string.sort_songs)) }
            }
            actions.share?.let { IconButton(it) { Icon(AppIcons.Share, contentDescription = stringResource(R.string.share)) } }
            extraActions()
        }
    }
}

/** The cover from edge to edge, melting into the page, and over its foot who this is and what can be done with it. */
@Composable
private fun DetailHeader(page: DetailPage, cover: String?, songs: List<Song>, actions: DetailActions, shade: Color, onCoverHeight: (Int) -> Unit) {
    val (credit, meta) = page.headerLines(songs)
    val artist = songs.firstOrNull()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val height = minOf(maxWidth, 440.dp)
        Cover(
            cover.artworkAt(HEADER_ART_PX),
            Modifier.fillMaxWidth().height(height).onSizeChanged { onCoverHeight(it.height) }.meltingAway(shade),
            RectangleShape,
            noteSize = 72.dp,
            icon = pageIcon(page.browseId, page.type),
        )
        Column(Modifier.fillMaxWidth().padding(horizontal = PAGE_GUTTER).padding(top = height - 72.dp, bottom = 14.dp)) {
            Text(page.title, style = MaterialTheme.typography.displayLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (page.type == BrowseType.ARTIST) {
                listOfNotNull(
                    page.subscriberCountText?.let { stringResource(R.string.subscribers, it.substringBefore(' ')) },
                    page.monthlyListenerCount?.let { stringResource(R.string.monthly_listeners, it.substringBefore(' ')) },
                ).forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = muted) }
            } else {
                if (credit.isNotBlank()) {
                    val id = artist?.artistId
                    Text(
                        credit,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (id != null) MaterialTheme.colorScheme.primary else muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.extraSmall)
                            .clickable(enabled = id != null) { id?.let { actions.openArtist(it, artist.artist) } }
                            .padding(vertical = 3.dp),
                    )
                }
                if (meta.isNotBlank()) Text(meta, style = MaterialTheme.typography.bodyMedium, color = muted)
            }
            if (songs.isNotEmpty() || page.subscription != null) {
                PlayButtons(songs, actions, Modifier.padding(top = 14.dp)) {
                    val library = page.library
                    val subscription = page.subscription
                    when {
                        library != null && actions.toggleLibrary != null ->
                            SaveButton(library.saved, R.string.add_to_library, R.string.remove_from_library, actions.toggleLibrary)
                        subscription != null && actions.toggleSubscription != null ->
                            SaveButton(subscription.subscribed, R.string.subscribe, R.string.unsubscribe, actions.toggleSubscription)
                    }
                    actions.more?.takeIf { songs.isNotEmpty() }?.let { more ->
                        IconButton({ more(songs) }) { Icon(AppIcons.More, contentDescription = stringResource(R.string.more)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayButtons(
    songs: List<Song>,
    actions: DetailActions,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PlayButton(isPlaying = false, onClick = { actions.play(songs) }, enabled = songs.isNotEmpty())
        Spacer(Modifier.width(12.dp))
        GlassButton(AppIcons.Shuffle, stringResource(R.string.shuffle), { actions.shuffle(songs) }, enabled = songs.isNotEmpty())
        Spacer(Modifier.weight(1f))
        trailing()
    }
}

@Composable
private fun SaveButton(saved: Boolean, add: Int, remove: Int, onClick: () -> Unit) {
    IconButton(onClick) {
        Icon(
            if (saved) AppIcons.Downloaded else AppIcons.AddCircle,
            contentDescription = stringResource(if (saved) remove else add),
            tint = if (saved) MaterialTheme.colorScheme.primary else LocalContentColor.current,
            modifier = Modifier.size(27.dp),
        )
    }
}

private fun LazyListScope.songItems(
    page: DetailPage,
    loaded: List<Song>,
    matches: List<IndexedValue<Song>>,
    query: String,
    currentSong: Song?,
    isPlaying: Boolean,
    actions: DetailActions,
) {
    if (matches.isEmpty()) {
        item(key = "nothing") {
            MessageState(if (loaded.isEmpty()) stringResource(R.string.no_tracks_here) else stringResource(R.string.nothing_matches, query))
        }
        return
    }
    val songs = matches.map { it.value }
    // An album's rows are told apart by number; its cover is already on the page.
    val numbers = if (page.type != BrowseType.ALBUM) null else {
        val tagged = loaded.useTrackTags()
        loaded.withIndex().associate { (index, song) -> song.videoId to (song.trackNumber.takeIf { tagged } ?: (index + 1)) }
    }
    val isCurrent = playingRowMatcher(songs, currentSong)
    itemsIndexed(matches, key = { _, match -> "${match.index}_${match.value.videoId}" }) { position, match ->
        val song = match.value
        SongRow(
            if (numbers != null) song else song.copy(thumbnailUrl = song.thumbnailUrl ?: page.thumbnailUrl),
            onClick = { actions.playSong(songs, position) },
            onLongPress = { actions.openSongMenu(song) },
            onSwipeToQueue = { actions.queueSong(song) },
            trackNumber = numbers?.get(song.videoId),
            isCurrent = isCurrent(song),
            isPlaying = isPlaying && isCurrent(song),
            pane = PanePart.of(position, matches.size),
        )
    }
}

private fun LazyListScope.suggestedItems(songs: List<Song>, currentSong: Song?, isPlaying: Boolean, actions: DetailActions) {
    if (songs.isEmpty()) return
    item(key = "suggested") { SectionHeader(stringResource(R.string.suggested), Modifier.padding(top = 12.dp)) }
    val isCurrent = playingRowMatcher(songs, currentSong)
    itemsIndexed(songs, key = { _, song -> "suggested-${song.videoId}" }) { index, song ->
        SongRow(
            song,
            onClick = { actions.playSong(songs, index) },
            onLongPress = { actions.openSongMenu(song) },
            onMore = null,
            isCurrent = isCurrent(song),
            isPlaying = isPlaying && isCurrent(song),
            pane = PanePart.of(index, songs.size),
            trailing = {
                IconButton({ actions.addSuggested(song) }) {
                    Icon(AppIcons.Add, contentDescription = stringResource(R.string.add_to_playlist), tint = MaterialTheme.colorScheme.primary)
                }
            },
        )
    }
}

/** An artist's best known songs, four to a page, swiped through sideways. */
@Composable
private fun TopSongs(songs: List<Song>, currentSong: Song?, isPlaying: Boolean, actions: DetailActions) {
    val isCurrent = playingRowMatcher(songs, currentSong)
    val state = rememberLazyListState()
    Column {
        SectionHeader(stringResource(R.string.top_songs))
        BoxWithConstraints {
            val width = trackColumnWidth(maxWidth)
            LazyRow(state = state, contentPadding = PaddingValues(horizontal = PAGE_GUTTER - 5.dp), flingBehavior = rememberSnapFlingBehavior(state)) {
                itemsIndexed(songs.chunked(SONGS_PER_COLUMN)) { page, column ->
                    Column(Modifier.width(width).padding(horizontal = 5.dp).glass(MaterialTheme.shapes.large).padding(vertical = 4.dp)) {
                        column.forEachIndexed { row, song ->
                            SongRow(
                                song,
                                onClick = { actions.playSong(songs, page * SONGS_PER_COLUMN + row) },
                                onLongPress = { actions.openSongMenu(song) },
                                isCurrent = isCurrent(song),
                                isPlaying = isPlaying && isCurrent(song),
                                gutter = PANE_GUTTER,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun LazyListScope.aboutItem(page: DetailPage) {
    val text = page.description?.takeIf { it.isNotBlank() && (page.type == BrowseType.ALBUM || page.type == BrowseType.ARTIST) } ?: return
    item(key = "about") {
        var expanded by rememberSaveable { mutableStateOf(false) }
        var clipped by remember { mutableStateOf(false) }
        Column(
            Modifier
                .padding(start = PANE_MARGIN, end = PANE_MARGIN, top = 4.dp, bottom = 12.dp)
                .fillMaxWidth()
                .glass(MaterialTheme.shapes.large)
                .clickable(enabled = clipped || expanded) { expanded = !expanded }
                .padding(16.dp),
        ) {
            Text(
                stringResource(if (page.type == BrowseType.ARTIST) R.string.about_artist else R.string.about_album),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (expanded) Int.MAX_VALUE else 3,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (!expanded) clipped = it.hasVisualOverflow },
                modifier = Modifier.animateContentSize().padding(top = 4.dp),
            )
            if (clipped || expanded) {
                Text(
                    stringResource(if (expanded) R.string.less else R.string.more),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

internal fun List<Song>.sortedForDetail(sort: SongSort): List<Song> = when (sort) {
    SongSort.DEFAULT -> this
    // Untagged tracks go last, in the order they came in: sorting is stable.
    SongSort.TRACK_NUMBER -> sortedBy { it.trackNumber ?: Int.MAX_VALUE }
    SongSort.TITLE_ASC -> sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
    SongSort.TITLE_DESC -> sortedWith(compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.title })
    SongSort.DATE_ADDED_ASC -> sortedBy { it.localDateAddedSeconds ?: Long.MAX_VALUE }
    // The exact reverse, so tracks without a date turn round with the rest.
    SongSort.DATE_ADDED_DESC -> reversed().sortedByDescending { it.localDateAddedSeconds ?: Long.MIN_VALUE }
}

/** The songs [query] finds, each with its place in the whole list. */
internal fun List<Song>.matching(query: String): List<IndexedValue<Song>> {
    val all = withIndex().toList()
    return if (query.isBlank()) all else all.filter { (_, song) -> song.matchesSearch(query) }
}

/** Who made it, then what kind of thing it is, its year, how many songs and how long. */
@Composable
private fun DetailPage.headerLines(songs: List<Song>): Pair<String, String> {
    val parts = subtitle.split("•", "·").map { it.trim() }.filter { it.isNotEmpty() }
    val year = parts.lastOrNull { it.length == 4 && it.all(Char::isDigit) }
    val kind = parts.firstOrNull { it.lowercase(Locale.ROOT) in KIND_WORDS }
    val credit = parts.filter { it != year && it != kind }.joinToString(", ")
    val kindName = when {
        LocalGroups.isArtist(browseId) -> R.string.artist
        LocalGroups.isDirectory(browseId) -> R.string.folder
        type == BrowseType.ALBUM -> R.string.album
        type == BrowseType.PLAYLIST -> R.string.playlist
        else -> null
    }?.let { stringResource(it) }
    val meta = listOfNotNull(
        // YouTube tells singles and EPs from albums, which the type alone does not.
        kind?.let { cardText(it) } ?: kindName,
        year,
        songs.size.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.track_count_plural, it, it) },
        songs.playtime(),
    )
    return credit to meta.joinToString(" · ")
}

private val KIND_WORDS = setOf("album", "single", "ep", "playlist", "artist", "podcast", "episode", "song", "video")

@Composable
private fun List<Song>.playtime(): String? {
    val minutes = (sumOf { it.durationMillis() } / 60_000).toInt()
    return when {
        minutes <= 0 -> null
        minutes < 60 -> stringResource(R.string.minutes_short, minutes)
        else -> stringResource(R.string.hours_minutes_short, minutes / 60, minutes % 60)
    }
}
