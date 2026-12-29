package com.music.bitchord.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.MoodGenre
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.ShelfLayout
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.retry
import com.music.bitchord.sharedui.resources.search_all
import com.music.bitchord.ui.components.ChipRow
import com.music.bitchord.ui.components.Cover
import com.music.bitchord.ui.components.MessageState
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.PlayingBars
import com.music.bitchord.ui.components.PullToRefresh
import com.music.bitchord.ui.components.Shelf
import com.music.bitchord.ui.components.SignInCard
import com.music.bitchord.ui.components.feedSkeleton
import com.music.bitchord.ui.components.playingItem
import com.music.bitchord.ui.components.springy
import com.music.bitchord.ui.theme.glass
import org.jetbrains.compose.resources.stringResource

/** The moods over Home, and the one its shelves are narrowed to. */
class HomeMoods(
    val all: List<MoodGenre>,
    val chosen: MoodGenre?,
    val shelves: UiState<List<HomeShelf>>,
    /** Null for everything again. */
    val choose: (MoodGenre?) -> Unit,
)

/** Where the app opens: what was heard lately, then YouTube Music's own shelves, or those of one mood. */
@Composable
fun HomeScreen(
    state: UiState<List<HomeShelf>>,
    listState: LazyListState,
    moods: HomeMoods,
    currentSong: Song?,
    isPlaying: Boolean,
    signedIn: Boolean,
    onSignIn: () -> Unit,
    onItemClick: (ShelfItem, String) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    onRetry: () -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    loadingMore: Boolean,
    onLoadMore: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val mood = moods.chosen
    Column(modifier) {
        if (moods.all.isNotEmpty()) {
            ChipRow(
                labels = listOf(stringResource(Res.string.search_all)) + moods.all.map { it.title },
                selected = moods.all.indexOf(mood) + 1,
                onSelect = { moods.choose(moods.all.getOrNull(it - 1)) },
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        if (mood != null) {
            MoodPage(
                state = moods.shelves,
                listState = remember(mood) { LazyListState() },
                onItemClick = { onItemClick(it, mood.title) },
                onItemLongPress = onItemLongPress,
                onRetry = { moods.choose(mood) },
                contentPadding = contentPadding,
            )
        } else {
            HomeFeed(
                state, listState, currentSong, isPlaying, signedIn, onSignIn, onItemClick, onItemLongPress,
                onRetry, refreshing, onRefresh, loadingMore, onLoadMore, contentPadding,
            )
        }
    }
}

@Composable
private fun HomeFeed(
    state: UiState<List<HomeShelf>>,
    listState: LazyListState,
    currentSong: Song?,
    isPlaying: Boolean,
    signedIn: Boolean,
    onSignIn: () -> Unit,
    onItemClick: (ShelfItem, String) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    onRetry: () -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    loadingMore: Boolean,
    onLoadMore: () -> Unit,
    contentPadding: PaddingValues,
) {
    val shelves = (state as? UiState.Success)?.data.orEmpty()
    val recent = remember(shelves) { shelves.firstOrNull()?.takeIf { it.isRecents() } }
    PullToRefresh(refreshing, onRefresh) {
        LazyColumn(Modifier.fillMaxSize(), listState, contentPadding) {
            if (!signedIn) {
                item(key = "signIn") { SignInCard(onSignIn, Modifier.padding(horizontal = PAGE_GUTTER, vertical = 8.dp)) }
            }
            when (state) {
                UiState.Loading -> feedSkeleton()
                is UiState.Error -> item(key = "error") {
                    MessageState(state.message, actionLabel = stringResource(Res.string.retry), onAction = onRetry)
                }
                is UiState.Success -> {
                    if (recent != null) {
                        item(key = "recent") {
                            RecentGrid(recent, currentSong, isPlaying, onClick = { onItemClick(it, recent.title) }, onLongPress = onItemLongPress)
                        }
                    }
                    itemsIndexed(if (recent == null) shelves else shelves.drop(1), key = { index, shelf -> "$index:${shelf.title}" }) { _, shelf ->
                        Shelf(
                            shelf = shelf,
                            onItemClick = { onItemClick(it, shelf.title) },
                            onItemLongPress = onItemLongPress,
                            currentSong = currentSong,
                            isPlaying = isPlaying,
                        )
                    }
                    if (loadingMore) feedSkeleton(shelves = 1)
                }
            }
        }
    }
    LoadMoreAtEnd(listState, enabled = state is UiState.Success && !loadingMore, onLoadMore)
}

private fun HomeShelf.isRecents() = title.equals(YtMusicRepository.RECENT_TITLE, ignoreCase = true) && layout != ShelfLayout.VIDEO

/**
 * Asks for the next page whenever the end of the list is in view.
 *
 * Looked at again each time a page lands and not only as the end comes into
 * view: a page that adds one short shelf leaves the end on screen.
 */
@Composable
fun LoadMoreAtEnd(listState: LazyListState, enabled: Boolean, onLoadMore: () -> Unit) {
    val load by rememberUpdatedState(onLoadMore)
    LaunchedEffect(listState, enabled) {
        if (!enabled) return@LaunchedEffect
        snapshotFlow {
            val layout = listState.layoutInfo
            val last = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
            layout.totalItemsCount > 0 && last >= layout.totalItemsCount - 4
        }.collect { atEnd -> if (atEnd) load() }
    }
}

private const val RECENT_COUNT = 6

@Composable
private fun RecentGrid(
    shelf: HomeShelf,
    currentSong: Song?,
    isPlaying: Boolean,
    onClick: (ShelfItem) -> Unit,
    onLongPress: (ShelfItem) -> Unit,
) {
    val items = remember(shelf) { shelf.items.take(RECENT_COUNT) }
    val playing = remember(items, currentSong) { items.playingItem(currentSong) }
    Column(Modifier.padding(horizontal = PAGE_GUTTER).padding(top = 6.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        items.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                pair.forEach { item ->
                    RecentTile(item, isPlaying && item === playing, { onClick(item) }, { onLongPress(item) }, Modifier.weight(1f))
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentTile(item: ShelfItem, isPlaying: Boolean, onClick: () -> Unit, onLongPress: () -> Unit, modifier: Modifier) {
    Row(
        modifier
            .springy()
            .height(58.dp)
            .glass(RoundedCornerShape(17.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongPress)
            .padding(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            Cover(item.thumbnailUrl.artworkAt(ROW_ART_PX), Modifier.fillMaxSize(), RoundedCornerShape(13.dp))
            if (isPlaying) PlayingBars()
        }
        Text(
            item.title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 9.dp),
        )
    }
}
