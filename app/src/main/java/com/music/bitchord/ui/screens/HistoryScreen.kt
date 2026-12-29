package com.music.bitchord.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.playingRowMatcher
import com.music.bitchord.ui.components.MessageState
import com.music.bitchord.ui.components.PanePart
import com.music.bitchord.ui.components.SongRow
import com.music.bitchord.ui.components.songListSkeleton

/** What the account has been listening to, newest first. */
@Composable
fun HistoryScreen(
    state: UiState<List<Song>>,
    listState: LazyListState,
    currentSong: Song?,
    isPlaying: Boolean,
    onSongClick: (List<Song>, Int) -> Unit,
    onSongMenu: (Song) -> Unit,
    onSongSwipe: (Song) -> Unit,
    onRetry: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier.fillMaxSize(), listState, contentPadding) {
        when (state) {
            is UiState.Loading -> songListSkeleton(count = 10)
            is UiState.Error -> item(key = "message") {
                MessageState(state.message, actionLabel = stringResource(R.string.try_again), onAction = onRetry)
            }
            is UiState.Success -> {
                val isCurrent = playingRowMatcher(state.data, currentSong)
                // The same song comes back as often as it was played.
                itemsIndexed(state.data, key = { index, song -> "${song.videoId}:$index" }) { index, song ->
                    SongRow(
                        song,
                        onClick = { onSongClick(state.data, index) },
                        onLongPress = { onSongMenu(song) },
                        onSwipeToQueue = { onSongSwipe(song) },
                        isCurrent = isCurrent(song),
                        isPlaying = isPlaying && isCurrent(song),
                        pane = PanePart.of(index, state.data.size),
                    )
                }
            }
        }
    }
}
