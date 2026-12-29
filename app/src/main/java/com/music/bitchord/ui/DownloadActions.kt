package com.music.bitchord.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.music.bitchord.R
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.download.DownloadTarget
import com.music.bitchord.download.Downloads
import com.music.bitchord.download.MediaTagger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Asks for songs to be saved to the phone, one by one or as a whole album or playlist. */
class DownloadActions(
    private val context: Context,
    private val scope: CoroutineScope,
    private val askToNotify: () -> Unit,
) {
    /** @param from the album or playlist [requested] is all of, to be kept as one. */
    fun start(requested: List<Song>, from: DownloadTarget? = null) {
        val cover = from?.thumbnailUrl
        val saved = Downloads.saved.value
        val songs = requested.filter { it.videoId !in saved }.map { song ->
            if (song.thumbnailUrl.isNullOrBlank() && !cover.isNullOrBlank()) song.copy(thumbnailUrl = cover) else song
        }
        if (songs.isNotEmpty() && !AppSettings.downloadsAllowedNow) {
            Toast.makeText(context, R.string.wifi_only_download_refusal, Toast.LENGTH_LONG).show()
            return
        }
        if (songs.isNotEmpty()) {
            askToNotify()
            songs.forEach { Downloads.enqueue(context, it, from?.title) }
        }
        if (from != null) {
            if (songs.isNotEmpty()) Downloads.markRequested(from.id, songs.map { it.videoId })
            Downloads.rememberCollection(from, requested)
            if (!cover.isNullOrBlank()) {
                scope.launch(Dispatchers.IO) {
                    MediaTagger.cacheArtwork(context, cover)?.let { Downloads.rememberCollectionArtwork(from.id, it) }
                }
            }
        }
        if (requested.size > 1) {
            val message = if (songs.isEmpty()) context.getString(R.string.already_downloaded)
            else context.resources.getQuantityString(R.plurals.downloading_song_count, songs.size, songs.size)
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
fun rememberDownloadActions(): DownloadActions {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    // Refusing costs the progress notification, not the download.
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    return remember {
        DownloadActions(context, scope) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
