package com.music.bitchord.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.LibraryPage
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.settings.LibrarySort
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.library_sign_in_description
import com.music.bitchord.sharedui.resources.new_playlist
import com.music.bitchord.sharedui.resources.on_device
import com.music.bitchord.sharedui.resources.retry
import com.music.bitchord.sharedui.resources.sign_in
import com.music.bitchord.ui.AppUi
import com.music.bitchord.ui.components.GRID_SPACING
import com.music.bitchord.ui.components.MessageState
import com.music.bitchord.ui.components.NewCard
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.PullToRefresh
import com.music.bitchord.ui.components.SheetRow
import com.music.bitchord.ui.components.Shelf
import com.music.bitchord.ui.components.ShelfCard
import com.music.bitchord.ui.components.feedSkeleton
import com.music.bitchord.ui.components.gridColumns
import com.music.bitchord.ui.components.shelfCardKeys
import com.music.bitchord.ui.icons.AppIcons
import org.jetbrains.compose.resources.stringResource

/** One of the Library's folders: the page [item] opens, behind [icon]. */
class LibraryLink(val item: ShelfItem, val icon: ImageVector)

/** The folders on this phone, what was downloaded whole, then the account's own collections. */
@Composable
fun LibraryScreen(
    signedIn: Boolean,
    state: UiState<LibraryPage>,
    listState: LazyListState,
    links: List<LibraryLink>,
    deviceItems: List<ShelfItem>,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    onNewPlaylist: () -> Unit,
    onShowAll: (HomeShelf) -> Unit,
    onSignIn: () -> Unit,
    onRetry: () -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val pinned by AppUi.host.pinnedPlaylists.collectAsStateWithLifecycle()
    val onDevice = stringResource(Res.string.on_device)
    // A new account has no Playlists shelf, and needs the way to make one most.
    val shelves = remember(state, pinned) {
        val loaded = (state as? UiState.Success)?.data?.shelves.orEmpty()
        val playlists = loaded.find { it.title == PLAYLISTS } ?: HomeShelf(PLAYLISTS, emptyList())
        listOf(playlists.pinnedFirst(pinned)) + loaded.filter { it.title != PLAYLISTS }
    }
    val shelf: @Composable (HomeShelf) -> Unit = { each ->
        Shelf(
            shelf = each.copy(items = each.items.take(SHELF_PREVIEW)),
            onItemClick = onItemClick,
            onItemLongPress = onItemLongPress,
            pinned = pinned,
            onShowAll = { onShowAll(each) }.takeIf { each.items.size > SHELF_PREVIEW },
            leading = if (each.title != PLAYLISTS) null else {
                { NewCard(stringResource(Res.string.new_playlist), onNewPlaylist) }
            },
        )
    }
    PullToRefresh(refreshing, onRefresh, modifier) {
        LazyColumn(Modifier.fillMaxSize(), listState, contentPadding) {
            item(key = "links") {
                Column(Modifier.padding(bottom = 8.dp)) {
                    links.forEach { link ->
                        SheetRow(link.item.title, { onItemClick(link.item) }, icon = link.icon, description = link.item.subtitle)
                    }
                }
            }
            if (deviceItems.isNotEmpty()) item(key = "device") { shelf(HomeShelf(onDevice, deviceItems)) }
            when {
                !signedIn -> {
                    item(key = PLAYLISTS) { shelf(shelves.first()) }
                    item(key = "signIn") {
                        MessageState(
                            stringResource(Res.string.library_sign_in_description),
                            actionLabel = stringResource(Res.string.sign_in),
                            onAction = onSignIn,
                        )
                    }
                }
                state is UiState.Error -> item(key = "error") {
                    MessageState(state.message, actionLabel = stringResource(Res.string.retry), onAction = onRetry)
                }
                state is UiState.Success -> shelves.forEach { each -> item(key = each.title) { shelf(each) } }
                else -> feedSkeleton(shelves = 2)
            }
        }
    }
}

private const val SHELF_PREVIEW = 8
private const val PLAYLISTS = YtMusicRepository.PLAYLISTS_SHELF

/** Everything in one shelf of the Library, in the order picked for it. */
@Composable
fun LibraryGridPage(
    shelf: HomeShelf,
    gridState: LazyGridState,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onNewPlaylist: (() -> Unit)? = null,
) {
    val pinned by AppUi.host.pinnedPlaylists.collectAsStateWithLifecycle()
    val sort by AppUi.host.librarySort.collectAsStateWithLifecycle()
    val items = remember(shelf, pinned, sort) { shelf.pinnedFirst(pinned).items.sortedBy(sort) }
    ShelfGridPage(items, gridState, onItemClick, onItemLongPress, contentPadding, modifier, pinned, onNewPlaylist)
}

/** Every one of [items], as a page of cards. */
@Composable
fun ShelfGridPage(
    items: List<ShelfItem>,
    gridState: LazyGridState,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    pinned: List<String> = emptyList(),
    onNewPlaylist: (() -> Unit)? = null,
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
            if (onNewPlaylist != null) {
                item(key = "leading") { NewCard(stringResource(Res.string.new_playlist), onNewPlaylist, Modifier.fillMaxWidth(), AppIcons.Add) }
            }
            itemsIndexed(items, key = { index, _ -> keys[index] }) { _, item ->
                ShelfCard(
                    item = item,
                    onClick = { onItemClick(item) },
                    onLongPress = { onItemLongPress(item) },
                    modifier = Modifier.fillMaxWidth(),
                    isPinned = item.browseId != null && item.browseId in pinned,
                )
            }
        }
    }
}

/** This shelf with the [pinned] cards at its head, in the order they were pinned. */
internal fun HomeShelf.pinnedFirst(pinned: List<String>): HomeShelf {
    val first = pinned.mapNotNull { id -> items.firstOrNull { it.browseId == id } }
    return if (first.isEmpty()) this else copy(items = first + (items - first.toSet()))
}

/** An order picked by hand is a stronger wish than a pin, so it moves the pinned cards too. */
private fun List<ShelfItem>.sortedBy(sort: LibrarySort): List<ShelfItem> = when (sort) {
    LibrarySort.DEFAULT -> this
    LibrarySort.TITLE_ASC -> sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
    LibrarySort.TITLE_DESC -> sortedWith(compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.title })
}
