package com.music.bitchord.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.LibraryPage
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.settings.LibrarySort
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.albums
import com.music.bitchord.sharedui.resources.artists
import com.music.bitchord.sharedui.resources.library_sign_in_description
import com.music.bitchord.sharedui.resources.on_device
import com.music.bitchord.sharedui.resources.playlists
import com.music.bitchord.sharedui.resources.retry
import com.music.bitchord.sharedui.resources.show_as_grid
import com.music.bitchord.sharedui.resources.show_as_list
import com.music.bitchord.sharedui.resources.sign_in
import com.music.bitchord.ui.AppUi
import com.music.bitchord.ui.components.ChipRow
import com.music.bitchord.ui.components.GRID_SPACING
import com.music.bitchord.ui.components.IconTile
import com.music.bitchord.ui.components.MediaRow
import com.music.bitchord.ui.components.MessageState
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.PANE_GUTTER
import com.music.bitchord.ui.components.PanePart
import com.music.bitchord.ui.components.PullToRefresh
import com.music.bitchord.ui.components.ShelfCard
import com.music.bitchord.ui.components.cardText
import com.music.bitchord.ui.components.gridColumns
import com.music.bitchord.ui.components.paneSlice
import com.music.bitchord.ui.components.shelfCardKeys
import com.music.bitchord.ui.components.songListSkeleton
import com.music.bitchord.ui.icons.AppIcons
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** One of the Library's folders: the page [item] opens, behind [icon]. */
class LibraryLink(val item: ShelfItem, val icon: ImageVector)

/** What the Library can be narrowed to. */
enum class LibraryKind(val title: StringResource) {
    PLAYLISTS(Res.string.playlists),
    ARTISTS(Res.string.artists),
    ALBUMS(Res.string.albums),
    ON_DEVICE(Res.string.on_device),
}

/** One row of the Library. [icon] stands for what has no picture of its own. */
class LibraryEntry(val item: ShelfItem, val kind: LibraryKind?, val icon: ImageVector? = null, val pinned: Boolean = false)

/** Everything in the Library as one list, the way it is sorted. */
@Composable
fun LibraryScreen(
    signedIn: Boolean,
    state: UiState<LibraryPage>,
    listState: LazyListState,
    links: List<LibraryLink>,
    deviceItems: List<ShelfItem>,
    /** Narrows the list to the titles with this in them. */
    query: String,
    sortLabel: String,
    onSort: () -> Unit,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    onSignIn: () -> Unit,
    onRetry: () -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val pinned by AppUi.host.pinnedPlaylists.collectAsStateWithLifecycle()
    val sort by AppUi.host.librarySort.collectAsStateWithLifecycle()
    val grid by AppUi.host.libraryGrid.collectAsStateWithLifecycle()
    var kind by rememberSaveable { mutableStateOf<LibraryKind?>(null) }
    val all = remember(state, links, deviceItems, pinned, sort) {
        libraryEntries(links, deviceItems, (state as? UiState.Success)?.data?.shelves.orEmpty(), pinned, sort)
    }
    val shown = remember(all, kind, query) {
        all.filter { (kind == null || it.kind == kind) && it.item.title.contains(query.trim(), ignoreCase = true) }
    }
    val keys = remember(shown) { shelfCardKeys(shown.map { it.item }) }
    val kinds = remember(all, kind) { LibraryKind.entries.filter { each -> each == kind || all.any { it.kind == each } } }
    Column(modifier) {
        // Tapped again, a kind lets go of the list.
        ChipRow(kinds.map { stringResource(it.title) }, kinds.indexOf(kind), { kind = kinds[it].takeIf { picked -> picked != kind } })
        PullToRefresh(refreshing, onRefresh) {
            BoxWithConstraints {
                val columns = gridColumns(maxWidth - PAGE_GUTTER * 2)
                LazyColumn(Modifier.fillMaxSize(), listState, contentPadding) {
                    item(key = "order") { OrderRow(sortLabel, onSort, grid, AppUi.host::setLibraryGrid) }
                    if (grid) {
                        items(shown.indices.chunked(columns), key = { "row:" + keys[it.first()] }) { row ->
                            Row(
                                Modifier.padding(horizontal = PAGE_GUTTER).padding(bottom = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(GRID_SPACING),
                            ) {
                                row.forEach { LibraryCard(shown[it], onItemClick, onItemLongPress, Modifier.weight(1f)) }
                                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    } else {
                        itemsIndexed(shown, key = { index, _ -> keys[index] }) { index, entry ->
                            LibraryRow(entry, PanePart.of(index, shown.size), onItemClick, onItemLongPress)
                        }
                    }
                    when {
                        !signedIn -> item(key = "signIn") {
                            MessageState(
                                stringResource(Res.string.library_sign_in_description),
                                actionLabel = stringResource(Res.string.sign_in),
                                onAction = onSignIn,
                            )
                        }
                        state is UiState.Error -> item(key = "error") {
                            MessageState(state.message, actionLabel = stringResource(Res.string.retry), onAction = onRetry)
                        }
                        state is UiState.Loading -> songListSkeleton()
                    }
                }
            }
        }
    }
}

/** How the list is sorted, and whether it is rows or covers. */
@Composable
private fun OrderRow(sortLabel: String, onSort: () -> Unit, grid: Boolean, onGrid: (Boolean) -> Unit) {
    val ink = MaterialTheme.colorScheme.onBackground
    Row(Modifier.fillMaxWidth().padding(start = PAGE_GUTTER - 8.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onSort).heightIn(min = 44.dp).padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(AppIcons.Sort, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
            Text(sortLabel, style = MaterialTheme.typography.labelLarge, color = ink)
        }
        Spacer(Modifier.weight(1f))
        IconButton({ onGrid(!grid) }) {
            Icon(
                if (grid) AppIcons.Rows else AppIcons.Grid,
                contentDescription = stringResource(if (grid) Res.string.show_as_list else Res.string.show_as_grid),
                tint = ink,
                modifier = Modifier.size(21.dp),
            )
        }
    }
}

@Composable
private fun LibraryRow(entry: LibraryEntry, part: PanePart, onClick: (ShelfItem) -> Unit, onLongPress: (ShelfItem) -> Unit) {
    val item = entry.item
    MediaRow(
        title = item.title,
        subtitle = cardText(item.subtitle),
        thumbnailUrl = item.thumbnailUrl.artworkAt(ROW_ART_PX),
        onClick = { onClick(item) },
        modifier = Modifier.paneSlice(part),
        onLongPress = { onLongPress(item) }.takeIf { entry.icon == null },
        coverShape = if (entry.kind == LibraryKind.ARTISTS) CircleShape else MaterialTheme.shapes.small,
        gutter = PANE_GUTTER,
        cover = entry.icon?.let { icon -> { IconTile(icon, Modifier.fillMaxSize()) } },
        trailing = if (!entry.pinned) null else {
            {
                Icon(
                    AppIcons.Pin,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp).size(18.dp),
                )
            }
        },
    )
}

@Composable
private fun LibraryCard(entry: LibraryEntry, onClick: (ShelfItem) -> Unit, onLongPress: (ShelfItem) -> Unit, modifier: Modifier) {
    ShelfCard(
        item = entry.item,
        onClick = { onClick(entry.item) },
        onLongPress = { onLongPress(entry.item) }.takeIf { entry.icon == null },
        modifier = modifier,
        isPinned = entry.pinned,
        round = entry.kind == LibraryKind.ARTISTS,
        icon = entry.icon,
    )
}

/**
 * The folders on this phone, then everything else: by title where a title order
 * was picked, otherwise pinned first and each feed in the order it came in.
 */
internal fun libraryEntries(
    links: List<LibraryLink>,
    deviceItems: List<ShelfItem>,
    shelves: List<HomeShelf>,
    pinned: List<String>,
    sort: LibrarySort,
): List<LibraryEntry> {
    val feeds = shelves.map { shelf -> SHELF_KINDS[shelf.title] to shelf.items }.sortedBy { (kind, _) -> kind?.ordinal ?: Int.MAX_VALUE }
    val rows = feeds.flatMap { (kind, items) ->
        items.map { item ->
            LibraryEntry(
                item, kind,
                icon = AppIcons.HeartFilled.takeIf { item.browseId == LIKED_MUSIC },
                pinned = item.browseId != null && item.browseId in pinned,
            )
        }
    }
    val device = deviceItems.map { LibraryEntry(it, LibraryKind.ON_DEVICE, pinned = it.browseId != null && it.browseId in pinned) }
    // Followed artists come in one feed and played ones in another, and most are in both.
    val unique = (rows + device).distinctBy { it.item.browseId ?: it.item }
    val byTitle = compareBy<LibraryEntry, String>(String.CASE_INSENSITIVE_ORDER) { it.item.title }
    val sorted = when (sort) {
        LibrarySort.DEFAULT -> unique.sortedBy {
            when {
                it.pinned -> pinned.indexOf(it.item.browseId)
                it.icon != null -> pinned.size
                else -> pinned.size + 1
            }
        }
        LibrarySort.TITLE_ASC -> unique.sortedWith(byTitle)
        LibrarySort.TITLE_DESC -> unique.sortedWith(byTitle.reversed())
    }
    return links.map { LibraryEntry(it.item, LibraryKind.ON_DEVICE, it.icon) } + sorted
}

/** The playlist YouTube Music keeps of everything liked. */
private const val LIKED_MUSIC = "VLLM"

private val SHELF_KINDS = mapOf(
    YtMusicRepository.PLAYLISTS_SHELF to LibraryKind.PLAYLISTS,
    "Albums" to LibraryKind.ALBUMS,
    "Artists" to LibraryKind.ARTISTS,
    "Subscriptions" to LibraryKind.ARTISTS,
)

/** Every one of [items], as a page of cards. */
@Composable
fun ShelfGridPage(
    items: List<ShelfItem>,
    gridState: LazyGridState,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val keys = remember(items) { shelfCardKeys(items) }
    BoxWithConstraints(modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(gridColumns(maxWidth - PAGE_GUTTER * 2)),
            state = gridState,
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(GRID_SPACING),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = PAGE_GUTTER),
        ) {
            itemsIndexed(items, key = { index, _ -> keys[index] }) { _, item ->
                ShelfCard(item, onClick = { onItemClick(item) }, onLongPress = { onItemLongPress(item) }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
