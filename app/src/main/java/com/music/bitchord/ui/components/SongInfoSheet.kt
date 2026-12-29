package com.music.bitchord.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import com.music.bitchord.data.SongInfo
import com.music.bitchord.data.SongInfoRepository
import com.music.bitchord.data.compactCount
import com.music.bitchord.data.model.Song

/** Where a track is from, how it is doing, and who made it. */
@Composable
fun SongInfoSheet(song: Song, onDismiss: () -> Unit) {
    var attempt by remember(song.videoId) { mutableIntStateOf(0) }
    val info by produceState<SongInfo?>(null, song, attempt) {
        value = null
        value = SongInfoRepository.load(song)
    }
    AppSheet(onDismiss) {
        SheetTrackHeader(song)
        val loaded = info
        FactRow(R.string.song_info_album, loaded, loaded?.album ?: song.albumName)
        FactRow(R.string.song_info_release_date, loaded, loaded?.releaseDate ?: loaded?.releaseYear)
        FactRow(R.string.song_info_views, loaded, loaded?.views?.let(::compactCount))
        FactRow(R.string.song_info_likes, loaded, loaded?.likes)
        FactRow(R.string.song_info_comments, loaded, loaded?.comments)
        loaded?.credits?.forEach { credit ->
            Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
                Text(credit.role, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(credit.text, style = MaterialTheme.typography.bodyLarge)
            }
        }
        if (loaded?.failed == true) {
            Text(
                stringResource(R.string.song_info_error),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            SheetRow(stringResource(R.string.song_info_retry), { attempt++ })
        }
    }
}

@Composable
private fun FactRow(label: Int, info: SongInfo?, value: String?) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        when {
            value == null && info == null -> {
                Text("", Modifier.weight(1f))
                CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
            }
            else -> Text(
                value ?: stringResource(R.string.song_info_unavailable),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f).padding(start = 16.dp),
            )
        }
    }
}
