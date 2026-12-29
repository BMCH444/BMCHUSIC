package com.music.bitchord.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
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
import org.jetbrains.compose.resources.stringResource

/** YouTube Music's moods and genres, two to a row, under the search field until something is typed. */
internal fun LazyListScope.moodTiles(state: UiState<List<MoodGenreSection>>, onClick: (MoodGenre) -> Unit) {
    val moods = (state as? UiState.Success)?.data?.flatMap(MoodGenreSection::items)?.distinctBy { it.browseId to it.params }
    if (moods.isNullOrEmpty()) return
    item(key = "moods") { SectionHeader(stringResource(Res.string.explore)) }
    items(moods.chunked(2), key = { row -> row.first().let { "mood:${it.browseId}|${it.params}" } }) { row ->
        Row(
            Modifier.padding(horizontal = PAGE_GUTTER).padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            row.forEach { MoodTile(it, { onClick(it) }, Modifier.weight(1f)) }
            if (row.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

/** YouTube's own colour for a mood is kept, as a stripe calmed down to sit in the app's palette. */
@Composable
private fun MoodTile(mood: MoodGenre, onClick: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val stripe = lerp(mood.stripeColor?.let { Color(it.toInt()) } ?: colors.primary, colors.primary, 0.3f)
    Row(
        modifier
            .height(56.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(colors.surfaceContainerHigh)
            .clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(6.dp).fillMaxHeight().background(stripe))
        Text(
            mood.title,
            style = MaterialTheme.typography.labelLarge,
            color = colors.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        )
    }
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
