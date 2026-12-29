package com.music.bitchord.ui.components

import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.download.DownloadState
import com.music.bitchord.download.Downloads
import com.music.bitchord.ui.icons.AppIcons
import kotlinx.coroutines.launch

/** Everything the song menu can ask for. A null action has no row. */
class SongMenuActions(
    val toggleLike: () -> Unit,
    val toggleDislike: () -> Unit,
    val addToPlaylist: () -> Unit,
    val startRadio: () -> Unit,
    val playNext: () -> Unit,
    val addToQueue: () -> Unit,
    val download: () -> Unit,
    val openAlbum: (String) -> Unit,
    val openArtist: (String) -> Unit,
    val showInfo: () -> Unit,
    val share: (() -> Unit)? = null,
    val removeFromPlaylist: (() -> Unit)? = null,
    val removeFromHistory: (() -> Unit)? = null,
    val copyLog: (() -> Unit)? = null,
)

/**
 * What can be done with one track.
 *
 * @param resolvingLinks the album and artist are still being looked up, so
 *   their rows wait rather than appear late and push the others about.
 */
@Composable
fun SongMenuSheet(
    song: Song,
    signedIn: Boolean,
    likeStatus: LikeStatus,
    resolvingLinks: Boolean,
    inQueue: Boolean,
    actions: SongMenuActions,
    onDismiss: () -> Unit,
) {
    val onPhone = song.localUri != null
    AppSheet(onDismiss) {
        SheetTrackHeader(song) {
            if (signedIn && !onPhone) {
                RateButton(AppIcons.Dislike, AppIcons.Disliked, R.string.dislike, likeStatus == LikeStatus.DISLIKE, actions.toggleDislike)
            }
            if (signedIn || onPhone) {
                RateButton(AppIcons.Heart, AppIcons.HeartFilled, R.string.like, likeStatus == LikeStatus.LIKE, actions.toggleLike)
            }
        }
        if (!inQueue) {
            SheetRow(stringResource(R.string.play_next), closing(actions.playNext), icon = AppIcons.PlayNext)
            SheetRow(stringResource(R.string.add_to_queue), closing(actions.addToQueue), icon = AppIcons.PlayLast)
        }
        SheetRow(stringResource(R.string.start_radio), closing(actions.startRadio), icon = AppIcons.Radio)
        if (signedIn || onPhone) {
            SheetRow(stringResource(R.string.add_to_playlist), closing(actions.addToPlaylist), icon = AppIcons.AddToPlaylist)
        }
        actions.removeFromPlaylist?.let {
            SheetRow(stringResource(R.string.remove_from_playlist), closing(it), icon = AppIcons.RemoveFromPlaylist)
        }
        DownloadRow(song, actions.download)
        LinkRow(AppIcons.Album, R.string.open_album, song.albumId, song.albumName, resolvingLinks) { id ->
            actions.openAlbum(id)
            close()
        }
        LinkRow(AppIcons.Artist, R.string.open_artist, song.artistId, song.artist, resolvingLinks) { id ->
            actions.openArtist(id)
            close()
        }
        actions.share?.let { SheetRow(stringResource(R.string.share), closing(it), icon = AppIcons.Share) }
        SheetRow(stringResource(R.string.song_info), closing(actions.showInfo), icon = AppIcons.Info)
        actions.removeFromHistory?.let {
            SheetRow(stringResource(R.string.remove_from_history), closing(it), icon = AppIcons.History)
        }
        actions.copyLog?.let { SheetRow(stringResource(R.string.copy_log), closing(it), icon = AppIcons.Bug) }
    }
}

/** The track a sheet is about, over its rows. */
@Composable
internal fun SheetTrackHeader(
    song: Song,
    title: String = song.title,
    subtitle: String = song.artist,
    trailing: @Composable RowScope.() -> Unit = {},
) = SheetHeader(song.artworkAt(ROW_ART_PX), title, subtitle, trailing)

@Composable
internal fun SheetHeader(cover: String?, title: String, subtitle: String, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(cover, Modifier.size(ROW_COVER))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing()
    }
    HorizontalDivider(Modifier.padding(horizontal = 24.dp).padding(bottom = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun RateButton(icon: ImageVector, chosenIcon: ImageVector, label: Int, chosen: Boolean, onClick: () -> Unit) {
    IconButton(onClick) {
        Icon(
            if (chosen) chosenIcon else icon,
            contentDescription = stringResource(label),
            tint = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LinkRow(icon: ImageVector, label: Int, id: String?, name: String?, resolving: Boolean, onOpen: (String) -> Unit) {
    if (id == null && !resolving) return
    SheetRow(
        stringResource(label),
        onClick = { id?.let(onOpen) },
        icon = icon,
        description = name.takeIf { id != null },
        enabled = id != null,
        trailing = if (id == null) ({ CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp) }) else null,
    )
}

/** Save the track, watch it being saved, or delete the saved copy. */
@Composable
private fun DownloadRow(song: Song, onDownload: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val active by Downloads.active.collectAsStateWithLifecycle()
    val saved by Downloads.saved.collectAsStateWithLifecycle()
    val recorded = saved[song.videoId]
    // Asked of the disk as well: the record outlives a file deleted elsewhere.
    val file by produceState(recorded?.let(Uri::parse), song.videoId, recorded) {
        value = Downloads.savedUri(context, song.videoId)
    }
    DisposableEffect(song.videoId) {
        onDispose { Downloads.dismissFailure(song.videoId) }
    }
    val primary = MaterialTheme.colorScheme.primary
    when (val state = active[song.videoId]) {
        is DownloadState.Queued -> SheetRow(
            stringResource(R.string.queued),
            onClick = { Downloads.cancel(song.videoId) },
            icon = AppIcons.Download,
            value = stringResource(R.string.cancel),
        )
        is DownloadState.Running -> SheetRow(
            stringResource(R.string.download_notification_title),
            onClick = { Downloads.cancel(song.videoId) },
            icon = AppIcons.Download,
            tint = primary,
            value = if (state.fraction > 0f) "${(state.fraction * 100).toInt()}%" else null,
        )
        is DownloadState.Failed -> SheetRow(
            state.reason,
            onClick = onDownload,
            icon = AppIcons.ErrorOutline,
            tint = MaterialTheme.colorScheme.error,
            value = stringResource(R.string.retry),
        )
        null -> when {
            file != null -> SheetRow(
                stringResource(R.string.saved_to_downloads),
                onClick = { scope.launch { Downloads.delete(context, song.videoId) } },
                icon = AppIcons.Downloaded,
                tint = primary,
                value = stringResource(R.string.delete),
            )
            song.localUri == null -> SheetRow(stringResource(R.string.download), onDownload, icon = AppIcons.Download)
        }
    }
}
