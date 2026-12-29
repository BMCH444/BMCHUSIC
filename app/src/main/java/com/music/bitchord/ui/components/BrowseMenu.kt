package com.music.bitchord.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UserPlaylist
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.download.DownloadState
import com.music.bitchord.download.Downloads
import com.music.bitchord.ui.icons.AppIcons

/**
 * An album or a playlist a menu was opened for.
 *
 * @property songs its tracks, where the page it came from has them; a card
 *   does not, and they are fetched when an action needs them.
 * @property playlist the user's own playlist behind it, if they can edit it.
 * @property fromCard opened from a card rather than from its own page, which
 *   is when "play" and "open" are worth a row.
 * @property downloadId the saved copy of it, if there is one.
 */
data class BrowseTarget(
    val browseId: String?,
    val title: String,
    val subtitle: String,
    val thumbnailUrl: String? = null,
    val type: BrowseType = BrowseType.OTHER,
    val songs: List<Song> = emptyList(),
    val playlist: UserPlaylist? = null,
    val fromCard: Boolean = true,
    val downloadId: String? = null,
)

/** Everything the menu of an album or a playlist can ask for. A null action has no row. */
class BrowseMenuActions(
    val playNext: () -> Unit,
    val addToQueue: () -> Unit,
    val play: (() -> Unit)? = null,
    val shuffle: (() -> Unit)? = null,
    val open: (() -> Unit)? = null,
    val addToPlaylists: (() -> Unit)? = null,
    val downloadAll: (() -> Unit)? = null,
    val share: (() -> Unit)? = null,
    val togglePin: (() -> Unit)? = null,
    val rename: ((String) -> Unit)? = null,
    val reorder: (() -> Unit)? = null,
    val delete: (() -> Unit)? = null,
    val deleteDownload: (() -> Unit)? = null,
)

@Composable
fun BrowseMenuSheet(target: BrowseTarget, pinned: Boolean, actions: BrowseMenuActions, onDismiss: () -> Unit) {
    var renaming by remember { mutableStateOf(false) }
    val rename = actions.rename
    if (renaming && rename != null) {
        NameSheet(
            title = stringResource(R.string.rename_playlist),
            initial = target.playlist?.title ?: target.title,
            confirm = stringResource(R.string.save_name),
            onConfirm = rename,
            onDismiss = onDismiss,
        )
        return
    }
    AppSheet(onDismiss) {
        SheetHeader(target.thumbnailUrl.artworkAt(ROW_ART_PX), target.title, cardText(target.subtitle))
        @Composable
        fun row(icon: ImageVector, label: Int, action: (() -> Unit)?) {
            if (action != null) SheetRow(stringResource(label), closing(action), icon = icon)
        }
        row(AppIcons.Play, R.string.play, actions.play)
        row(AppIcons.Shuffle, R.string.shuffle, actions.shuffle)
        row(AppIcons.PlayNext, R.string.play_next, actions.playNext)
        row(AppIcons.PlayLast, R.string.add_to_queue, actions.addToQueue)
        row(AppIcons.AddToPlaylist, R.string.add_to_playlist, actions.addToPlaylists)
        actions.downloadAll?.let { DownloadAllRow(target, closing(it)) }
        row(AppIcons.Open, target.type.openLabel(), actions.open)
        row(AppIcons.Pin, if (pinned) R.string.unpin else R.string.pin, actions.togglePin)
        row(AppIcons.Share, R.string.share, actions.share)
        if (rename != null) SheetRow(stringResource(R.string.rename), { renaming = true }, icon = AppIcons.Pencil)
        row(AppIcons.Reorder, R.string.reorder_songs, actions.reorder)
        actions.delete?.let {
            ConfirmedRow(stringResource(R.string.delete_playlist), stringResource(R.string.delete_playlist_confirmation, target.title), closing(it))
        }
        actions.deleteDownload?.let {
            ConfirmedRow(stringResource(R.string.delete_download), stringResource(R.string.delete_download_confirmation, target.title), closing(it))
        }
    }
}

/** A row that cannot be undone: the first tap only asks. */
@Composable
private fun ConfirmedRow(label: String, question: String, onConfirm: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    val error = MaterialTheme.colorScheme.error
    if (asking) {
        SheetRow(question, onConfirm, icon = AppIcons.Trash, tint = error, labelColor = error)
    } else {
        SheetRow(label, { asking = true }, icon = AppIcons.Trash)
    }
}

@Composable
private fun DownloadAllRow(target: BrowseTarget, onDownload: () -> Unit) {
    val active by Downloads.active.collectAsStateWithLifecycle()
    val requested by Downloads.requested.collectAsStateWithLifecycle()
    val saved by Downloads.saved.collectAsStateWithLifecycle()
    val waiting = target.browseId?.let { requested[it] }.orEmpty().any { id ->
        active[id].let { it is DownloadState.Queued || it is DownloadState.Running }
    }
    val downloaded = !waiting && target.songs.isNotEmpty() && target.songs.all { it.videoId in saved }
    SheetRow(
        stringResource(R.string.download_all),
        onDownload,
        icon = if (downloaded) AppIcons.Downloaded else AppIcons.Download,
        value = when {
            waiting -> stringResource(R.string.downloading)
            downloaded -> stringResource(R.string.downloaded)
            else -> null
        },
    )
}

private fun BrowseType.openLabel(): Int = when (this) {
    BrowseType.ALBUM -> R.string.open_album
    BrowseType.ARTIST -> R.string.open_artist
    BrowseType.PLAYLIST -> R.string.open_playlist
    BrowseType.OTHER -> R.string.open
}
