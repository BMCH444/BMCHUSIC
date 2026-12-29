package com.music.bitchord.ui.components

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.music.bitchord.R
import com.music.bitchord.data.settings.LibrarySort
import com.music.bitchord.data.settings.LocalMusicSort
import com.music.bitchord.data.settings.SongSort

/** One choice out of a few orders, each with its name. */
@Composable
private fun <T> SortSheet(options: List<T>, selected: T, label: (T) -> Int, onSelect: (T) -> Unit, onDismiss: () -> Unit) {
    AppSheet(onDismiss, title = stringResource(R.string.sort_songs)) {
        options.forEach { option ->
            SheetRow(stringResource(label(option)), closing { onSelect(option) }, selected = option == selected)
        }
    }
}

/** @param numbered whether any song carries a track number to go by. */
@Composable
fun SongSortSheet(selected: SongSort, numbered: Boolean, onSelect: (SongSort) -> Unit, onDismiss: () -> Unit) = SortSheet(
    SongSort.entries.filter { numbered || it != SongSort.TRACK_NUMBER },
    selected,
    {
        when (it) {
            SongSort.DEFAULT -> R.string.sort_default
            SongSort.TRACK_NUMBER -> R.string.sort_track_number
            SongSort.TITLE_ASC -> R.string.sort_title_ascending
            SongSort.TITLE_DESC -> R.string.sort_title_descending
            SongSort.DATE_ADDED_ASC -> R.string.sort_date_added_oldest
            SongSort.DATE_ADDED_DESC -> R.string.sort_date_added
        }
    },
    onSelect,
    onDismiss,
)

@Composable
fun FolderSortSheet(selected: LocalMusicSort, onSelect: (LocalMusicSort) -> Unit, onDismiss: () -> Unit) = SortSheet(
    LocalMusicSort.entries,
    selected,
    {
        when (it) {
            LocalMusicSort.TITLE_ASC -> R.string.sort_title_ascending
            LocalMusicSort.TITLE_DESC -> R.string.sort_title_descending
            LocalMusicSort.DATE_ADDED -> R.string.sort_date_added
            LocalMusicSort.DATE_MODIFIED -> R.string.sort_date_modified
        }
    },
    onSelect,
    onDismiss,
)

@Composable
fun LibrarySortSheet(selected: LibrarySort, onSelect: (LibrarySort) -> Unit, onDismiss: () -> Unit) =
    SortSheet(LibrarySort.entries, selected, { it.label }, onSelect, onDismiss)

val LibrarySort.label: Int
    @StringRes get() = when (this) {
        LibrarySort.DEFAULT -> R.string.sort_default
        LibrarySort.TITLE_ASC -> R.string.sort_title_ascending
        LibrarySort.TITLE_DESC -> R.string.sort_title_descending
    }
