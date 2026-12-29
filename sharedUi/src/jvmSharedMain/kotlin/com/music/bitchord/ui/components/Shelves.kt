package com.music.bitchord.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.CARD_ART_PX
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.ShelfLayout
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.ui.icons.AppIcons
import com.music.bitchord.ui.theme.glass

/**
 * Which of these cards is the track that is playing. By id where one of them
 * has it, by name otherwise: the catalogue lists a song and its video apart.
 */
fun List<ShelfItem>.playingItem(song: Song?): ShelfItem? {
    song ?: return null
    return firstOrNull { it.videoId == song.videoId }
        ?: firstOrNull { it.videoId != null && it.title == song.title && it.subtitle.contains(song.artist) }
}

/** One heading and what is under it: track rows four to a page, or covers side by side. */
@Composable
fun Shelf(
    shelf: HomeShelf,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: ((ShelfItem) -> Unit)?,
    modifier: Modifier = Modifier,
    currentSong: Song? = null,
    isPlaying: Boolean = false,
    onShowAll: (() -> Unit)? = null,
) {
    val playing = remember(shelf.items, currentSong) { shelf.items.playingItem(currentSong) }
    Column(modifier.padding(bottom = 18.dp)) {
        SectionHeader(shelfText(shelf.title), subtitle = shelfText(shelf.subtitle), onShowAll = onShowAll)
        if (shelf.layout == ShelfLayout.LIST) {
            TrackPages(shelf.items, onItemClick, onItemLongPress, playing, isPlaying)
        } else {
            val keys = remember(shelf.items) { shelfCardKeys(shelf.items) }
            LazyRow(
                contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
                horizontalArrangement = Arrangement.spacedBy(GRID_SPACING),
            ) {
                itemsIndexed(shelf.items, key = { index, _ -> keys[index] }) { _, item ->
                    ShelfCard(
                        item = item,
                        onClick = { onItemClick(item) },
                        onLongPress = onItemLongPress?.let { { it(item) } },
                        isPlaying = isPlaying && item === playing,
                    )
                }
            }
        }
    }
}

private const val TRACKS_PER_PAGE = 4

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrackPages(
    items: List<ShelfItem>,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: ((ShelfItem) -> Unit)?,
    playing: ShelfItem?,
    isPlaying: Boolean,
) {
    val pages = remember(items) { items.chunked(TRACKS_PER_PAGE) }
    BoxWithConstraints {
        val width = trackColumnWidth(maxWidth)
        val state = rememberLazyListState()
        LazyRow(state = state, contentPadding = PaddingValues(horizontal = PAGE_GUTTER - 5.dp), flingBehavior = rememberSnapFlingBehavior(state)) {
            items(pages) { page ->
                Column(Modifier.width(width).padding(horizontal = 5.dp).glass(MaterialTheme.shapes.large).padding(vertical = 4.dp)) {
                    page.forEach { item ->
                        MediaRow(
                            title = item.title,
                            subtitle = cardText(item.subtitle),
                            thumbnailUrl = item.thumbnailUrl.artworkAt(ROW_ART_PX),
                            onClick = { onItemClick(item) },
                            onLongPress = onItemLongPress?.let { { it(item) } },
                            downloadedId = item.videoId,
                            isCurrent = item === playing,
                            isPlaying = isPlaying && item === playing,
                            gutter = PANE_GUTTER,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ShelfCard(
    item: ShelfItem,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)?,
    modifier: Modifier = Modifier.width(SHELF_CARD_WIDTH),
    isPlaying: Boolean = false,
    isPinned: Boolean = false,
    /** An artist's picture is round. */
    round: Boolean = false,
    icon: ImageVector? = null,
) {
    Column(
        modifier
            .springy()
            // Square at the foot: a round corner would cut into the last line.
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongPress),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
            if (icon != null) IconTile(icon, Modifier.fillMaxSize(), COVER_SHAPE, size = 48.dp)
            else Cover(item.thumbnailUrl.artworkAt(CARD_ART_PX), Modifier.fillMaxSize(), if (round) CircleShape else COVER_SHAPE, noteSize = 34.dp)
            if (isPlaying) PlayingBars()
        }
        CardText(item.title, cardText(item.subtitle), isPinned)
    }
}

private val COVER_SHAPE = RoundedCornerShape(20.dp)

@Composable
private fun CardText(title: String, subtitle: String, isPinned: Boolean = false) {
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (isPinned) {
            Icon(AppIcons.Pin, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 4.dp).size(14.dp))
        }
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    Text(
        subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(bottom = 6.dp),
    )
}

/**
 * One key per card in a shelf, unique however the cards repeat: a lazy row
 * throws on a key it has seen twice, and a shelf can list one release twice.
 */
fun shelfCardKeys(items: List<ShelfItem>): List<String> {
    val seen = HashMap<String, Int>()
    return items.map { item ->
        val base = "card:" + (item.browseId ?: item.videoId ?: item.title)
        val count = (seen[base] ?: 0) + 1
        seen[base] = count
        if (count == 1) base else "$base#$count"
    }
}
