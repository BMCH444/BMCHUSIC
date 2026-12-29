package com.music.bitchord.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.download.DownloadProgress
import com.music.bitchord.download.DownloadSession
import com.music.bitchord.download.Downloads
import com.music.bitchord.ui.components.MediaRow
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.icons.AppIcons

/** The way to the downloads page, on the title bar only while there is something there to see. */
@Composable
fun DownloadsButton(onClick: () -> Unit) {
    val session by DownloadSession.state.collectAsStateWithLifecycle()
    if (!session.visible) return
    val failed = session.failed > 0
    val tint = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    IconButton(onClick) {
        Box(contentAlignment = Alignment.Center) {
            if (session.busy) {
                CircularProgressIndicator(
                    progress = { session.fraction.coerceAtLeast(0.02f) },
                    modifier = Modifier.size(28.dp),
                    color = tint,
                    strokeWidth = 2.dp,
                )
            }
            Icon(
                when {
                    failed -> AppIcons.ErrorOutline
                    session.busy -> AppIcons.Download
                    else -> AppIcons.Downloaded
                },
                contentDescription = when {
                    session.busy -> stringResource(R.string.downloads_progress, (session.fraction * 100).toInt())
                    failed -> pluralStringResource(R.plurals.downloads_failed_count, session.failed, session.failed)
                    else -> stringResource(R.string.downloads_finished)
                },
                tint = tint,
                modifier = Modifier.size(if (session.busy) 16.dp else 24.dp),
            )
        }
    }
}

/** Everything asked for since the app was opened: what is on its way, what arrived, what failed. */
@Composable
fun DownloadsScreen(onCleared: () -> Unit, contentPadding: PaddingValues, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val session by DownloadSession.state.collectAsStateWithLifecycle()
    val items = remember(session.items) { session.items.sortedBy { it.sequence } }
    DisposableEffect(Unit) {
        onDispose { DownloadSession.markSeen() }
    }
    LazyColumn(modifier.fillMaxSize(), contentPadding = contentPadding) {
        item(key = "summary") {
            Column(Modifier.fillMaxWidth().padding(start = PAGE_GUTTER, end = 6.dp, bottom = 6.dp)) {
                Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        session.summary(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (session.failed > 0 && !session.busy) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    if (session.busy) {
                        TextButton({ items.filterNot { it.progress.settled }.forEach { Downloads.cancel(it.videoId) } }) {
                            Text(stringResource(R.string.cancel_all))
                        }
                    } else if (items.isNotEmpty()) {
                        TextButton({
                            DownloadSession.clear()
                            onCleared()
                        }) { Text(stringResource(R.string.clear)) }
                    }
                }
                if (session.busy) LinearProgressIndicator({ session.fraction }, Modifier.fillMaxWidth().padding(end = 12.dp))
            }
        }
        items(items, key = { it.videoId }) { item ->
            DownloadRow(
                item,
                onCancel = { Downloads.cancel(item.videoId) },
                onRetry = { Downloads.enqueue(context, item.song, item.from) },
            )
        }
    }
}

@Composable
private fun DownloadRow(item: DownloadSession.Item, onCancel: () -> Unit, onRetry: () -> Unit) {
    val progress = item.progress
    MediaRow(
        title = item.song.title,
        subtitle = when (progress) {
            is DownloadProgress.Queued -> stringResource(R.string.queued)
            is DownloadProgress.Running ->
                if (progress.fraction > 0f) stringResource(R.string.downloading_progress, (progress.fraction * 100).toInt())
                else stringResource(R.string.starting)
            is DownloadProgress.Done -> item.song.artist
            is DownloadProgress.Failed -> progress.reason
        },
        thumbnailUrl = item.song.artworkAt(ROW_ART_PX),
        onClick = { if (progress is DownloadProgress.Failed) onRetry() },
        explicit = item.song.isExplicit == true,
        trailing = {
            when (progress) {
                is DownloadProgress.Failed -> TextButton(onRetry) { Text(stringResource(R.string.retry)) }
                is DownloadProgress.Done -> Icon(
                    AppIcons.Downloaded,
                    contentDescription = stringResource(R.string.downloaded),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(12.dp).size(20.dp),
                )
                else -> IconButton(onCancel) {
                    Icon(AppIcons.Close, contentDescription = stringResource(R.string.cancel), modifier = Modifier.size(20.dp))
                }
            }
        },
    )
}

@Composable
private fun DownloadSession.State.summary(): String {
    val parts = listOfNotNull(
        waiting.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.download_waiting_count, it, it) },
        finished.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.download_done_count, it, it) },
        failed.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.download_failed_count, it, it) },
    )
    return when {
        parts.isEmpty() -> stringResource(R.string.nothing_downloading)
        busy || failed > 0 -> parts.joinToString(" · ")
        else -> pluralStringResource(R.plurals.all_songs_downloaded, finished, finished)
    }
}
