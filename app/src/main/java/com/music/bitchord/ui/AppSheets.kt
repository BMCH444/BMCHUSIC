package com.music.bitchord.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.auth.WebSessionMode
import com.music.bitchord.data.DOWNLOADS_PAGE
import com.music.bitchord.data.LocalGroups
import com.music.bitchord.data.LocalPlaylistStore
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.TrackLog
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UserPlaylist
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.SongSort
import com.music.bitchord.download.DownloadTarget
import com.music.bitchord.download.Downloads
import com.music.bitchord.ui.components.AccountSheet
import com.music.bitchord.ui.components.AppLanguageSheet
import com.music.bitchord.ui.components.BrowseMenuActions
import com.music.bitchord.ui.components.BrowseMenuSheet
import com.music.bitchord.ui.components.BrowseTarget
import com.music.bitchord.ui.components.FolderSortSheet
import com.music.bitchord.ui.components.LibrarySortSheet
import com.music.bitchord.ui.components.NewPlaylistSheet
import com.music.bitchord.ui.components.PlaylistPickerSheet
import com.music.bitchord.ui.components.SleepTimerSheet
import com.music.bitchord.ui.components.SongInfoSheet
import com.music.bitchord.ui.components.SongMenuActions
import com.music.bitchord.ui.components.SongMenuSheet
import com.music.bitchord.ui.components.SongSortSheet
import com.music.bitchord.ui.components.TranslationLanguageSheet
import com.music.bitchord.ui.components.UpdateSheet
import com.music.bitchord.ui.video.LyricsVideoSheet
import java.util.Locale
import kotlinx.coroutines.launch

/** Shows the sheet that is open, if one is. */
@Composable
fun AppSheets(app: AppState) {
    val sheet = app.sheet ?: return
    // A sheet replaced by another still reports that it closed: that must not close the new one.
    val dismiss = { if (app.sheet === sheet) app.sheet = null }
    val viewModel = app.viewModel
    key(sheet) {
        when (sheet) {
            is Sheet.SongMenu -> SongMenu(app, sheet, dismiss)
            is Sheet.SongInfo -> SongInfoSheet(sheet.song, dismiss)
            is Sheet.BrowseMenu -> BrowseMenu(app, sheet.target, dismiss)
            is Sheet.AddToPlaylist -> AddToPlaylist(app, sheet.songs, dismiss)
            is Sheet.NewPlaylist -> NewPlaylistSheet(
                onDevice = false,
                onCreate = { title, privacy ->
                    viewModel.createPlaylist(title, privacy, sheet.songs) { made ->
                        if (!made) app.notify(R.string.playlist_not_created)
                        else if (sheet.songs.isNotEmpty()) app.notify(R.string.song_added_to_playlist)
                    }
                },
                onDismiss = dismiss,
            )
            is Sheet.AddToDevicePlaylist -> AddToDevicePlaylist(app, sheet.song, dismiss)
            is Sheet.NewDevicePlaylist -> NewPlaylistSheet(
                onDevice = true,
                onCreate = { title, _ ->
                    OfflinePlaylists.create(title, listOfNotNull(sheet.song))
                    if (sheet.song != null) app.notify(R.string.song_added_to_playlist)
                },
                onDismiss = dismiss,
            )
            is Sheet.SongSort -> {
                val sorts by AppSettings.detailSongSorts.collectAsStateWithLifecycle()
                SongSortSheet(
                    sorts[sheet.browseId] ?: SongSort.DEFAULT,
                    sheet.numbered,
                    { AppSettings.setDetailSongSort(sheet.browseId, it) },
                    dismiss,
                )
            }
            is Sheet.FolderSort -> {
                val downloads = sheet.browseId == DOWNLOADS_PAGE
                val sort by (if (downloads) AppSettings.downloadedMusicSort else AppSettings.localMusicSort).collectAsStateWithLifecycle()
                FolderSortSheet(sort, if (downloads) AppSettings::setDownloadedMusicSort else AppSettings::setLocalMusicSort, dismiss)
            }
            Sheet.LibrarySort -> {
                val sort by AppSettings.librarySort.collectAsStateWithLifecycle()
                LibrarySortSheet(sort, AppSettings::setLibrarySort, dismiss)
            }
            Sheet.SleepTimer -> SleepTimerSheet(dismiss)
            Sheet.Accounts -> {
                val accounts by viewModel.googleAccounts.collectAsStateWithLifecycle()
                val account by viewModel.activeAccountId.collectAsStateWithLifecycle()
                val profile by viewModel.activeProfileId.collectAsStateWithLifecycle()
                AccountSheet(
                    accounts,
                    account,
                    profile,
                    onSelect = { selected, channel -> viewModel.selectProfile(selected.accountId, channel.profileId) },
                    onAdd = { app.webSession = WebSessionMode.SIGN_IN },
                    onRemove = { viewModel.removeAccount(it.accountId) },
                    onDismiss = dismiss,
                )
            }
            Sheet.AppLanguage -> AppLanguageSheet(dismiss)
            Sheet.TranslationLanguage -> TranslationLanguageSheet(dismiss)
            Sheet.Update -> {
                val update by viewModel.updateAvailable.collectAsStateWithLifecycle()
                update?.let { UpdateSheet(it, dismiss) }
            }
            is Sheet.LyricsVideo -> LyricsVideoSheet(sheet.request, dismiss)
        }
    }
}

@Composable
private fun SongMenu(app: AppState, sheet: Sheet.SongMenu, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val viewModel = app.viewModel
    val playback = app.playback
    var resolving by remember { mutableStateOf(false) }
    val song = sheet.song.withLinks { resolving = it }
    val signedIn by viewModel.signedIn.collectAsStateWithLifecycle()
    val details by viewModel.detailStack.collectAsStateWithLifecycle()
    LaunchedEffect(song.videoId) { viewModel.loadLikeStatus(song.videoId) }
    // The page the menu was opened on, when it is a playlist this song can be taken out of.
    val page = details.lastOrNull()?.browseId?.takeUnless { sheet.playing || sheet.inQueue }
    val remove: (() -> Unit)? = when {
        page == null -> null
        song.setVideoId != null && viewModel.editablePlaylist(page) != null -> {
            { viewModel.removeFromPlaylist(page, song) }
        }
        song.localUri != null && OfflinePlaylists.isOfflinePlaylist(page) -> {
            { OfflinePlaylists.remove(page, song) }
        }
        LocalPlaylistStore.getPlaylist(page) != null -> {
            {
                LocalPlaylistStore.removeSong(page, song)
                viewModel.reloadLocalDetail(page)
            }
        }
        else -> null
    }
    SongMenuSheet(
        song = song,
        signedIn = signedIn,
        likeStatus = viewModel.likeStatus(song),
        resolvingLinks = resolving,
        inQueue = sheet.inQueue,
        actions = SongMenuActions(
            toggleLike = { viewModel.toggleLike(song) },
            toggleDislike = {
                val previous = viewModel.toggleDislike(song.videoId)
                if (previous != null && shouldSkipAfterDislike(previous, song.videoId, playback.player.song?.videoId)) playback.next()
            },
            addToPlaylist = {
                if (song.isPhoneFile()) {
                    app.sheet = Sheet.AddToDevicePlaylist(song)
                } else {
                    viewModel.loadPlaylists()
                    app.sheet = Sheet.AddToPlaylist(listOf(song))
                }
            },
            startRadio = { playback.startRadio(song) },
            playNext = { playback.playNext(listOf(song)) },
            addToQueue = { playback.addToQueue(listOf(song)) },
            download = { app.downloads.start(listOf(song.withDuration(playback.player.durationMs, playback.player.song))) },
            openAlbum = { app.openAlbum(it, song) },
            openArtist = { app.openArtist(it, song.artist) },
            showInfo = { app.sheet = Sheet.SongInfo(song) },
            share = { app.share(songUrl(song.videoId), song.title) }.takeIf { song.localUri == null && song.videoId.isNotBlank() },
            removeFromPlaylist = remove,
            removeFromHistory = song.feedbackToken?.takeIf { sheet.inHistory }?.let { token ->
                { viewModel.removeFromHistory(token, onFailure = { app.notify(R.string.remove_from_history_failed) }) }
            },
            copyLog = if (!sheet.playing) null else {
                {
                    scope.launch {
                        val log = TrackLog.forTrack(song)
                        val lines = log.lineSequence().count()
                        clipboard.setText(AnnotatedString(log))
                        val copied = context.resources.getQuantityString(R.plurals.log_copied_line_count, lines, lines)
                        Toast.makeText(context, copied, Toast.LENGTH_SHORT).show()
                    }
                }
            },
        ),
        onDismiss = onDismiss,
    )
}

/** Songs opened from the phone's storage; one downloaded from YouTube still goes in the account's playlists. */
private fun Song.isPhoneFile() = localUri != null && (videoId.startsWith("content://") || videoId.startsWith("file://"))

/** The player knows how long the song playing is, where its row did not say. */
private fun Song.withDuration(durationMs: Long, playing: Song?): Song =
    if (durationMillis() > 0L || playing?.videoId != videoId || durationMs <= 0L) this
    else copy(durationText = "%d:%02d".format(Locale.ROOT, durationMs / 60_000, durationMs / 1000 % 60))

@Composable
private fun BrowseMenu(app: AppState, target: BrowseTarget, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val viewModel = app.viewModel
    val playback = app.playback
    val id = target.browseId
    LaunchedEffect(id) { viewModel.resolvePlaylistOwnership(id) }
    val signedIn by viewModel.signedIn.collectAsStateWithLifecycle()
    val owned by viewModel.playlistOwned.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val pinned by AppSettings.pinnedPlaylists.collectAsStateWithLifecycle()

    // A playlist can be the account's, made on this phone, or imported to it.
    val online = playlists.firstOrNull { signedIn && it.browseId == id && owned[id] == true }
    val onPhone = OfflinePlaylists.get(id)?.takeUnless { it.isLiked }
    val imported = id?.let { LocalPlaylistStore.getPlaylist(it) }
    val fromCard = target.fromCard
    val remote = id != null && !id.startsWith("local:")
    val pinnable = target.type == BrowseType.PLAYLIST && id != null &&
        !id.startsWith(OfflinePlaylists.PREFIX) && !id.startsWith(LocalGroups.PREFIX)
    fun withSongs(action: (List<Song>) -> Unit): () -> Unit = { app.withSongsOf(target, action) }

    BrowseMenuSheet(
        target = target.copy(
            playlist = online
                ?: onPhone?.let { UserPlaylist(it.id, it.title, "", null) }
                ?: imported?.let { UserPlaylist(it.id, it.title, "", null) },
        ),
        pinned = id in pinned,
        actions = BrowseMenuActions(
            playNext = withSongs(playback::playNext),
            addToQueue = withSongs(playback::addToQueue),
            play = withSongs { playback.playAll(it, shuffled = false) }.takeIf { fromCard },
            shuffle = withSongs { playback.playAll(it, shuffled = true) }.takeIf { fromCard },
            open = if (!fromCard || id == null) null else {
                { viewModel.openDetail(id, target.title, target.subtitle, target.thumbnailUrl, target.type) }
            },
            addToPlaylists = if (target.type != BrowseType.ALBUM || !remote || !signedIn) null else withSongs {
                viewModel.loadPlaylists()
                app.sheet = Sheet.AddToPlaylist(it)
            },
            downloadAll = if (!remote && imported == null) null else withSongs { songs ->
                app.downloads.start(
                    songs,
                    id?.takeIf { target.type != BrowseType.ARTIST }?.let {
                        DownloadTarget(it, target.title, target.subtitle, target.thumbnailUrl, playlist = target.type == BrowseType.PLAYLIST)
                    },
                )
            },
            share = when {
                !remote -> null
                target.type == BrowseType.PLAYLIST -> ({ app.share("https://music.youtube.com/playlist?list=${id.removePrefix("VL")}", target.title) })
                target.type == BrowseType.ALBUM -> ({ app.share("https://music.youtube.com/browse/$id", target.title) })
                else -> null
            },
            togglePin = if (!pinnable) null else {
                {
                    if (!AppSettings.togglePinnedPlaylist(id) && id !in pinned) {
                        app.notify(context.getString(R.string.pinned_playlist_limit, AppSettings.MAX_PINNED_PLAYLISTS))
                    }
                }
            },
            rename = when {
                online != null -> { name -> viewModel.renamePlaylist(online, name) }
                onPhone != null -> { name ->
                    OfflinePlaylists.rename(onPhone.browseId, name)
                    viewModel.retitleDetail(onPhone.browseId, name.trim())
                }
                imported != null -> { name ->
                    LocalPlaylistStore.renamePlaylist(imported.browseId, name.trim())
                    viewModel.retitleDetail(imported.browseId, name.trim())
                }
                else -> null
            },
            reorder = online?.let { { app.startReorder(it) } },
            delete = when {
                online != null -> ({ viewModel.deletePlaylist(online) })
                onPhone != null -> ({
                    app.closePage(onPhone.browseId)
                    OfflinePlaylists.delete(onPhone.browseId)
                })
                imported != null -> ({
                    app.closePage(imported.browseId)
                    LocalPlaylistStore.deletePlaylist(imported.browseId)
                })
                else -> null
            },
            deleteDownload = target.downloadId?.let { record ->
                { scope.launch { Downloads.deleteCollection(context.applicationContext, record) } }
            },
        ),
        onDismiss = onDismiss,
    )
}

private fun AppState.closePage(browseId: String) {
    if (viewModel.detailStack.value.lastOrNull()?.browseId == browseId) viewModel.closeDetail()
}

/** Hands [action] every song of [target], loading them if need be, each marked with where it is from. */
private fun AppState.withSongsOf(target: BrowseTarget, action: (List<Song>) -> Unit) {
    val id = target.browseId
    fun mark(songs: List<Song>) = action(
        songs.map {
            it.copy(
                albumName = it.albumName ?: target.title.takeIf { target.type == BrowseType.ALBUM },
                playbackSource = target.title,
                playbackSourceType = PlaybackSourceType.BROWSE,
                playbackSourceId = id,
            )
        },
    )
    when {
        target.songs.isNotEmpty() -> mark(target.songs)
        id == null -> notify(R.string.no_tracks_here)
        else -> viewModel.collectSongs(id, target.thumbnailUrl) { result ->
            result.fold(::mark) { error -> error.message?.let(::notify) ?: notify(R.string.couldnt_load_tracks) }
        }
    }
}

@Composable
private fun AddToPlaylist(app: AppState, songs: List<Song>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val viewModel = app.viewModel
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val loading by viewModel.playlistsLoading.collectAsStateWithLifecycle()
    PlaylistPickerSheet(
        playlists = playlists,
        loading = loading,
        onAdd = { picked ->
            val single = songs.singleOrNull()
            if (single != null) {
                viewModel.addToPlaylists(picked, single) { added, there, failed ->
                    app.notify(context.addedMessage(added, there > 0 && failed == 0))
                }
            } else {
                // Counts songs here, not playlists.
                viewModel.addSongsToPlaylists(picked, songs) { added, there, failed ->
                    app.notify(context.addedMessage(added.coerceAtMost(1), there > 0 && failed == 0))
                }
            }
        },
        onNew = { app.sheet = Sheet.NewPlaylist(songs) },
        onDismiss = onDismiss,
    )
}

@Composable
private fun AddToDevicePlaylist(app: AppState, song: Song, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val playlists by OfflinePlaylists.playlists.collectAsStateWithLifecycle()
    PlaylistPickerSheet(
        playlists = playlists.map { playlist ->
            val count = playlist.songs.size
            UserPlaylist(
                playlistId = playlist.id,
                title = playlist.title,
                subtitle = pluralStringResource(R.plurals.song_count_plural, count, count),
                thumbnailUrl = playlist.songs.firstNotNullOfOrNull { it.thumbnailUrl }.takeUnless { playlist.isLiked },
            )
        },
        loading = false,
        onAdd = { picked ->
            val result = OfflinePlaylists.add(picked.map { it.playlistId }, listOf(song))
            app.notify(context.addedMessage(result.added, result.alreadyThere > 0))
        },
        onNew = { app.sheet = Sheet.NewDevicePlaylist(song) },
        onDismiss = onDismiss,
    )
}

/** @param added how many playlists took the song. */
private fun Context.addedMessage(added: Int, alreadyThere: Boolean): String = when {
    added > 1 -> resources.getQuantityString(R.plurals.added_to_playlists_notice, added, added)
    added == 1 -> getString(R.string.song_added_to_playlist)
    alreadyThere -> getString(R.string.song_already_in_playlist)
    else -> getString(R.string.failed)
}
