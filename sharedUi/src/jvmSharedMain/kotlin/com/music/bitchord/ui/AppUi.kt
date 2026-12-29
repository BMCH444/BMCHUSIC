package com.music.bitchord.ui

import androidx.compose.runtime.Composable
import com.music.bitchord.data.settings.LibrarySort
import kotlinx.coroutines.flow.StateFlow

/** What the pages here need from the app around them. Installed once, at start. */
interface AppUiHost {
    /** Playlist browse ids pinned to the front of the Library's Playlists shelf, in pin order. */
    val pinnedPlaylists: StateFlow<List<String>>

    /** How the Library is ordered. */
    val librarySort: StateFlow<LibrarySort>

    /** Whether the Library is covers side by side rather than rows. */
    val libraryGrid: StateFlow<Boolean>

    fun setLibraryGrid(on: Boolean)

    /** Video ids of the tracks already downloaded, for the mark on their rows. */
    @Composable
    fun downloadedIds(): Set<String>
}

object AppUi {
    @Volatile
    private var installed: AppUiHost? = null

    fun install(host: AppUiHost) {
        installed = host
    }

    val host: AppUiHost
        get() = checkNotNull(installed) { "AppUi.install was not called" }
}
