package com.music.bitchord.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.music.bitchord.R
import com.music.bitchord.data.DEVICE_PAGE
import com.music.bitchord.data.DOWNLOADS_PAGE
import com.music.bitchord.data.LocalPlaylist
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.download.Downloads
import com.music.bitchord.download.SavedCollection
import com.music.bitchord.ui.icons.AppIcons

@Composable
fun libraryLinks(): List<LibraryLink> {
    fun link(title: String, subtitle: String, browseId: String, icon: ImageVector) =
        LibraryLink(ShelfItem(title = title, subtitle = subtitle, thumbnailUrl = null, videoId = null, browseId = browseId), icon)
    return listOf(
        link(stringResource(R.string.downloads), stringResource(R.string.downloaded_songs), DOWNLOADS_PAGE, AppIcons.Download),
        link(stringResource(R.string.local_music), stringResource(R.string.audio_files_on_device), DEVICE_PAGE, AppIcons.Folder),
    )
}

/** What lives on this phone and has a page of its own: albums saved whole, and playlists kept here. */
@Composable
fun libraryDeviceItems(
    releases: List<SavedCollection>,
    imported: List<LocalPlaylist>,
): List<ShelfItem> {
    val downloadedPlaylist = stringResource(R.string.downloaded_playlist)
    return releases.map { release ->
        ShelfItem(
            title = release.title,
            subtitle = release.subtitle.ifBlank { if (release.playlist) downloadedPlaylist else "" },
            thumbnailUrl = release.thumbnailUrl,
            videoId = null,
            browseId = Downloads.pageIdFor(release.id),
        )
    } + imported.map { playlist ->
        ShelfItem(
            title = playlist.title,
            subtitle = stringResource(R.string.local_playlist_subtitle, playlist.songs.size),
            thumbnailUrl = playlist.songs.firstOrNull { !it.thumbnailUrl.isNullOrBlank() }?.thumbnailUrl,
            videoId = null,
            browseId = playlist.browseId,
        )
    }
}
