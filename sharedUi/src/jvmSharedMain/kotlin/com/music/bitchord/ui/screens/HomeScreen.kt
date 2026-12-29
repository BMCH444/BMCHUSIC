package com.music.bitchord.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.CARD_ART_PX
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.ShelfLayout
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.continue_listening
import com.music.bitchord.sharedui.resources.now_playing
import com.music.bitchord.sharedui.resources.pause
import com.music.bitchord.sharedui.resources.play
import com.music.bitchord.sharedui.resources.retry
import com.music.bitchord.ui.components.Cover
import com.music.bitchord.ui.components.MessageState
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.PlayingBars
import com.music.bitchord.ui.components.PullToRefresh
import com.music.bitchord.ui.components.SectionHeader
import com.music.bitchord.ui.components.Shelf
import com.music.bitchord.ui.components.SignInCard
import com.music.bitchord.ui.components.faded
import com.music.bitchord.ui.components.feedSkeleton
import com.music.bitchord.ui.components.playingItem
import com.music.bitchord.ui.components.shelfText
import com.music.bitchord.ui.icons.AppIcons
import com.music.bitchord.ui.theme.isNight
import org.jetbrains.compose.resources.stringResource

/** Where the app opens: the track to carry on with, what was heard lately, then YouTube Music's own shelves. */
@Composable
fun HomeScreen(
    state: UiState<List<HomeShelf>>,
    listState: LazyListState,
    currentSong: Song?,
    isPlaying: Boolean,
    signedIn: Boolean,
    onSignIn: () -> Unit,
    onPlayPause: () -> Unit,
    onOpenPlayer: () -> Unit,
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
    val shelves = (state as? UiState.Success)?.data.orEmpty()
    val recent = remember(shelves) { shelves.firstOrNull()?.takeIf { it.isRecents() } }
    PullToRefresh(refreshing, onRefresh, modifier) {
        LazyColumn(Modifier.fillMaxSize(), listState, contentPadding) {
            if (!signedIn) {
                item(key = "signIn") { SignInCard(onSignIn, Modifier.padding(horizontal = PAGE_GUTTER, vertical = 8.dp)) }
            }
            if (currentSong != null) {
                item(key = "resume") {
                    ResumeCard(
                        title = currentSong.title,
                        artist = currentSong.artist,
                        artworkUrl = currentSong.artworkAt(CARD_ART_PX),
                        isPlaying = isPlaying,
                        onPlay = onPlayPause,
                        onOpen = onOpenPlayer,
                    )
                }
            } else {
                recent?.items?.firstOrNull { it.videoId != null }?.let { last ->
                    item(key = "resume") {
                        val play = { onItemClick(last, recent.title) }
                        ResumeCard(last.title, last.subtitle, last.thumbnailUrl.artworkAt(CARD_ART_PX), isPlaying = false, onPlay = play, onOpen = play)
                    }
                }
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

@Composable
private fun ResumeCard(
    title: String,
    artist: String,
    artworkUrl: String?,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onOpen: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val fill = if (colors.isNight) colors.primaryContainer else colors.primary
    val ink = if (colors.isNight) colors.onPrimaryContainer else colors.onPrimary
    Row(
        Modifier
            .padding(horizontal = PAGE_GUTTER, vertical = 8.dp)
            .fillMaxWidth()
            .height(172.dp)
            .clip(MaterialTheme.shapes.large)
            .background(fill)
            .clickable(onClick = onOpen),
    ) {
        Column(Modifier.weight(1f).fillMaxHeight().padding(start = 18.dp, end = 12.dp, top = 16.dp, bottom = 16.dp)) {
            Text(
                stringResource(if (isPlaying) Res.string.now_playing else Res.string.continue_listening),
                style = MaterialTheme.typography.labelMedium,
                color = ink,
                maxLines = 1,
                modifier = Modifier.faded(0.8f),
            )
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                color = ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                artist,
                style = MaterialTheme.typography.bodySmall,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp).faded(0.8f),
            )
            Spacer(Modifier.weight(1f))
            Surface(onClick = onPlay, shape = CircleShape, color = ink, contentColor = fill, modifier = Modifier.size(44.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        if (isPlaying) AppIcons.Pause else AppIcons.Play,
                        contentDescription = stringResource(if (isPlaying) Res.string.pause else Res.string.play),
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }
        Cover(artworkUrl, Modifier.fillMaxHeight().aspectRatio(0.86f), RectangleShape, noteSize = 40.dp)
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
    Column(Modifier.padding(bottom = 18.dp)) {
        SectionHeader(shelfText(shelf.title))
        Column(Modifier.padding(horizontal = PAGE_GUTTER), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    pair.forEach { item ->
                        RecentTile(item, isPlaying && item === playing, { onClick(item) }, { onLongPress(item) }, Modifier.weight(1f))
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentTile(item: ShelfItem, isPlaying: Boolean, onClick: () -> Unit, onLongPress: () -> Unit, modifier: Modifier) {
    Row(
        modifier
            .height(56.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .combinedClickable(onClick = onClick, onLongClick = onLongPress),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
            Cover(item.thumbnailUrl.artworkAt(ROW_ART_PX), Modifier.fillMaxSize(), RectangleShape)
            if (isPlaying) PlayingBars()
        }
        Text(
            item.title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
    }
}
