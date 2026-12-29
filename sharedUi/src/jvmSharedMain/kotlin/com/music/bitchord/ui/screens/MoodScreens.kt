package com.music.bitchord.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.MoodGenre
import com.music.bitchord.data.model.MoodGenreSection
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.UiState
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.explore
import com.music.bitchord.sharedui.resources.retry
import com.music.bitchord.ui.components.MessageState
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.SectionHeader
import com.music.bitchord.ui.components.Shelf
import com.music.bitchord.ui.components.feedSkeleton
import com.music.bitchord.ui.components.springy
import com.music.bitchord.ui.theme.glass
import org.jetbrains.compose.resources.stringResource

/** YouTube Music's moods and genres, two to a row, under the search field until something is typed. */
internal fun LazyListScope.moodTiles(state: UiState<List<MoodGenreSection>>, onClick: (MoodGenre) -> Unit) {
    val moods = (state as? UiState.Success)?.data?.flatMap(MoodGenreSection::items)?.distinctBy { it.browseId to it.params }
    if (moods.isNullOrEmpty()) return
    item(key = "moods") { SectionHeader(stringResource(Res.string.explore)) }
    items(moods.chunked(2), key = { row -> row.first().let { "mood:${it.browseId}|${it.params}" } }) { row ->
        Row(
            Modifier.padding(horizontal = PAGE_GUTTER).padding(bottom = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            row.forEach { MoodTile(it, { onClick(it) }, Modifier.weight(1f)) }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

/** A mood in YouTube's own colour for it, with a small picture tucked into the corner. */
@Composable
private fun MoodTile(mood: MoodGenre, onClick: () -> Unit, modifier: Modifier) {
    val glass = MaterialTheme.glass
    val shape = RoundedCornerShape(19.dp)
    val color = remember(mood) { tileColor(mood) }
    Box(
        modifier
            .springy()
            .height(92.dp)
            .clip(shape)
            .background(Brush.linearGradient(listOf(color, lerp(color, Color.Black, 0.32f))))
            .border(1.dp, glass.edgeBrush, shape)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        TileArt(
            seed = mood.title.hashCode(),
            color = color,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 9.dp, y = 9.dp)
                .rotate(if (LocalLayoutDirection.current == LayoutDirection.Rtl) -22f else 22f)
                .size(66.dp),
        )
        Text(
            mood.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 14.dp, end = 54.dp, top = 10.dp),
        )
    }
}

/** YouTube's colour, deep enough for white words; one out of the title where it gives none. */
private fun tileColor(mood: MoodGenre): Color {
    var color = mood.stripeColor?.let { Color(it.toInt()).copy(alpha = 1f) } ?: Color.hsl(mood.title.hashCode().mod(360).toFloat(), 0.5f, 0.45f)
    while (color.luminance() > 0.17f) color = lerp(color, Color.Black, 0.08f)
    return color
}

/** The playlists of one mood or genre. */
@Composable
fun MoodPage(
    state: UiState<List<HomeShelf>>,
    listState: LazyListState,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    onRetry: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier.fillMaxSize(), listState, contentPadding) {
        when (state) {
            UiState.Loading -> feedSkeleton()
            is UiState.Error -> item {
                MessageState(state.message, actionLabel = stringResource(Res.string.retry), onAction = onRetry)
            }
            is UiState.Success -> itemsIndexed(state.data, key = { index, shelf -> "$index:${shelf.title}" }) { _, shelf ->
                Shelf(shelf, onItemClick, onItemLongPress)
            }
        }
    }
}
