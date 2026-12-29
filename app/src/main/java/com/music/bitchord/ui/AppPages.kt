package com.music.bitchord.ui

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.auth.WebSessionMode
import com.music.bitchord.data.DEVICE_PAGE
import com.music.bitchord.data.DOWNLOADS_PAGE
import com.music.bitchord.data.LocalMediaRepository
import com.music.bitchord.data.LocalPlaylistStore
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.model.BrowseItem
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.DetailPage
import com.music.bitchord.data.model.EntityType
import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.SearchHistoryEntity
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.SongSort
import com.music.bitchord.data.toGroup
import com.music.bitchord.download.DownloadSession
import com.music.bitchord.download.Downloads
import com.music.bitchord.playback.PlayerState
import com.music.bitchord.playback.QueueSource
import com.music.bitchord.playback.contextEntryKey
import com.music.bitchord.ui.components.BrowseTarget
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.PageTopBar
import com.music.bitchord.ui.components.ReorderPlaylistPage
import com.music.bitchord.ui.components.SearchField
import com.music.bitchord.ui.components.TabHeader
import com.music.bitchord.ui.components.label
import com.music.bitchord.ui.icons.AppIcons
import com.music.bitchord.ui.navigation.AppRoute
import com.music.bitchord.ui.screens.CrashReportsScreen
import com.music.bitchord.ui.screens.DetailActions
import com.music.bitchord.ui.screens.DetailScreen
import com.music.bitchord.ui.screens.DownloadsButton
import com.music.bitchord.ui.screens.DownloadsScreen
import com.music.bitchord.ui.screens.HistoryScreen
import com.music.bitchord.ui.screens.HomeMoods
import com.music.bitchord.ui.screens.HomeScreen
import com.music.bitchord.ui.screens.LibraryScreen
import com.music.bitchord.ui.screens.LocalFolder
import com.music.bitchord.ui.screens.LocalFolderState
import com.music.bitchord.ui.screens.LocalFolderTab
import com.music.bitchord.ui.screens.MoodPage
import com.music.bitchord.ui.screens.SearchActions
import com.music.bitchord.ui.screens.SearchScreen
import com.music.bitchord.ui.screens.SearchUi
import com.music.bitchord.ui.screens.SettingsScreen
import com.music.bitchord.ui.screens.ShelfGridPage
import com.music.bitchord.ui.screens.libraryDeviceItems
import com.music.bitchord.ui.screens.libraryLinks
import java.time.LocalTime
import kotlinx.coroutines.launch

/** How much of the foot of a page the mini player and the tabs float over. */
val LocalFloorRoom = compositionLocalOf { 0.dp }

/** Lets the last row be scrolled clear of what floats over the page. */
private val PagePadding: PaddingValues
    @Composable get() = PaddingValues(top = 4.dp, bottom = LocalFloorRoom.current + 16.dp)

@Composable
private fun BarButton(icon: ImageVector, label: Int, highlighted: Boolean = false, onClick: () -> Unit) {
    IconButton(onClick) {
        Icon(
            icon,
            contentDescription = stringResource(label),
            tint = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
internal fun TabPage(app: AppState, index: Int, player: PlayerState, listState: LazyListState) = when (index) {
    TAB_HOME -> HomeTab(app, player, listState)
    TAB_SEARCH -> SearchTab(app, player, listState)
    else -> LibraryTab(app, listState)
}

/** The top of a tab. Its picture leads to the account and the settings. */
@Composable
private fun TabTop(app: AppState, title: String, actions: @Composable RowScope.() -> Unit) {
    val account by app.viewModel.account.collectAsStateWithLifecycle()
    TabHeader(title, account?.thumbnailUrl, onAvatar = { app.navigator.push(AppRoute.Settings) }, actions = actions)
}

@Composable
private fun greeting(): String = stringResource(
    when (LocalTime.now().hour) {
        in 4..11 -> R.string.good_morning
        in 12..17 -> R.string.good_afternoon
        else -> R.string.good_evening
    },
)

@Composable
private fun HomeTab(app: AppState, player: PlayerState, listState: LazyListState) {
    val viewModel = app.viewModel
    val state by viewModel.home.collectAsStateWithLifecycle()
    val explore by viewModel.explore.collectAsStateWithLifecycle()
    val mood by viewModel.homeMood.collectAsStateWithLifecycle()
    val moodShelves by viewModel.homeMoodShelves.collectAsStateWithLifecycle()
    val signedIn by viewModel.signedIn.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val loadingMore by viewModel.homeLoadingMore.collectAsStateWithLifecycle()
    val update by viewModel.updateAvailable.collectAsStateWithLifecycle()
    val downloading by DownloadSession.state.collectAsStateWithLifecycle()
    val openPhoneFiles = rememberPhoneFilesOpener(viewModel)
    val downloads = stringResource(R.string.downloads)
    LaunchedEffect(Unit) {
        viewModel.onHomeShown()
        viewModel.onExploreShown()
    }
    BackHandler(mood != null) { viewModel.chooseHomeMood(null) }
    Column {
        TabTop(app, greeting()) {
            if (update != null) BarButton(AppIcons.Upgrade, R.string.software_update, highlighted = true) { app.sheet = Sheet.Update }
            if (signedIn) BarButton(AppIcons.Clock, R.string.listening_history) { app.openHistory() }
            if (downloading.visible) DownloadsButton { app.navigator.push(AppRoute.Downloads) }
            else BarButton(AppIcons.Download, R.string.downloads) {
                openPhoneFiles()
                viewModel.openDetail(DOWNLOADS_PAGE, downloads)
            }
        }
        HomeScreen(
            state = state,
            listState = listState,
            moods = HomeMoods(
                all = remember(explore) { (explore as? UiState.Success)?.data.orEmpty().flatMap { it.items }.distinctBy { it.title }.take(HOME_MOODS) },
                chosen = mood,
                shelves = moodShelves,
                choose = viewModel::chooseHomeMood,
            ),
            currentSong = player.song,
            isPlaying = player.isPlaying,
            signedIn = signedIn,
            onSignIn = { app.webSession = WebSessionMode.SIGN_IN },
            onItemClick = { item, shelf -> app.openOrPlay(item, QueueSource(shelf, PlaybackSourceType.HOME)) },
            onItemLongPress = app::openMenu,
            onRetry = viewModel::loadHome,
            refreshing = MainViewModel.Feed.HOME in refreshing,
            onRefresh = { viewModel.refresh(MainViewModel.Feed.HOME) },
            loadingMore = loadingMore,
            onLoadMore = viewModel::loadMoreHome,
            contentPadding = PagePadding,
        )
    }
}

/** The rest are a tap away, on the search page. */
private const val HOME_MOODS = 16

@Composable
private fun LibraryTab(app: AppState, listState: LazyListState) {
    val viewModel = app.viewModel
    val state by viewModel.library.collectAsStateWithLifecycle()
    val signedIn by viewModel.signedIn.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val sort by AppSettings.librarySort.collectAsStateWithLifecycle()
    val saved by Downloads.saved.collectAsStateWithLifecycle()
    val collections by Downloads.collections.collectAsStateWithLifecycle()
    val imported by LocalPlaylistStore.playlists.collectAsStateWithLifecycle()
    val releases = remember(saved, collections) { Downloads.savedReleases() }
    val openPhoneFiles = rememberPhoneFilesOpener(viewModel)
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val field = remember { FocusRequester() }
    fun closeSearch() {
        searching = false
        query = ""
    }
    LaunchedEffect(Unit) { viewModel.onLibraryShown() }
    BackHandler(searching) { closeSearch() }
    Column {
        TabTop(app, stringResource(R.string.library)) {
            DownloadsButton { app.navigator.push(AppRoute.Downloads) }
            BarButton(if (searching) AppIcons.Close else AppIcons.Search, if (searching) R.string.close_search else R.string.search_this_list) {
                if (searching) closeSearch() else searching = true
            }
            BarButton(AppIcons.Add, R.string.new_playlist) { app.sheet = Sheet.NewPlaylist() }
        }
        if (searching) {
            SearchField(
                query,
                { query = it },
                stringResource(R.string.search_this_list),
                Modifier.padding(horizontal = PAGE_GUTTER).padding(bottom = 8.dp),
                focusRequester = field,
            )
            LaunchedEffect(Unit) { field.requestFocus() }
        }
        LibraryScreen(
            signedIn = signedIn,
            state = state,
            listState = listState,
            links = libraryLinks(),
            deviceItems = libraryDeviceItems(releases, imported),
            query = query,
            sortLabel = stringResource(sort.label),
            onSort = { app.sheet = Sheet.LibrarySort },
            onItemClick = { item ->
                if (item.browseId == DEVICE_PAGE || item.browseId == DOWNLOADS_PAGE) openPhoneFiles()
                app.openItem(item)
            },
            onItemLongPress = app::openMenu,
            onSignIn = { app.webSession = WebSessionMode.SIGN_IN },
            onRetry = viewModel::loadLibrary,
            refreshing = MainViewModel.Feed.LIBRARY in refreshing,
            onRefresh = { viewModel.refresh(MainViewModel.Feed.LIBRARY) },
            contentPadding = PagePadding,
        )
    }
}

/** Asks to read the phone's audio files when that has not been allowed yet; a no-op once it has. */
@Composable
private fun rememberPhoneFilesOpener(viewModel: MainViewModel): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            viewModel.reloadLocalDetail(DEVICE_PAGE)
            viewModel.reloadLocalDetail(DOWNLOADS_PAGE)
            viewModel.loadLibrarySongs()
        }
    }
    val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    return { if (!LocalMediaRepository.hasStoragePermission(context)) launcher.launch(permission) }
}

@Composable
private fun SearchTab(app: AppState, player: PlayerState, listState: LazyListState) {
    val context = LocalContext.current
    val viewModel = app.viewModel
    val playback = app.playback
    val query by viewModel.query.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val loadingMore by viewModel.searchLoadingMore.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val quickResults by viewModel.typeaheadResults.collectAsStateWithLifecycle()
    val history by viewModel.searchHistory.collectAsStateWithLifecycle()
    val moods by viewModel.explore.collectAsStateWithLifecycle()
    val source by viewModel.searchSource.collectAsStateWithLifecycle()
    val deviceResults by viewModel.libraryResults.collectAsStateWithLifecycle()
    val scrollReset by viewModel.searchScrollReset.collectAsStateWithLifecycle()
    val openPhoneFiles = rememberPhoneFilesOpener(viewModel)
    LaunchedEffect(Unit) { viewModel.onExploreShown() }
    val searchSource = QueueSource(stringResource(R.string.search), PlaybackSourceType.SEARCH)
    fun open(item: BrowseItem) = viewModel.openDetail(item.browseId, item.title, item.subtitle, item.thumbnailUrl, item.type)
    Column {
        TabTop(app, stringResource(R.string.search)) {}
        SearchScreen(
            ui = SearchUi(
                query, filter, results, loadingMore, suggestions, quickResults, history, moods,
                onDevice = source == SearchSource.LIBRARY,
                deviceResults = deviceResults,
            ),
            actions = SearchActions(
                changeQuery = viewModel::onQueryChange,
                submit = viewModel::submitSearch,
                search = viewModel::searchFor,
                changeFilter = viewModel::onFilterChange,
                searchDevice = { onDevice ->
                    if (onDevice) openPhoneFiles()
                    viewModel.setSearchSource(if (onDevice) SearchSource.LIBRARY else SearchSource.YOUTUBE)
                },
                loadMore = viewModel::loadMoreSearchResults,
                playSong = { song ->
                    viewModel.recordEntity(SearchHistoryEntity(song.videoId, song.title, song.artist, song.thumbnailUrl, EntityType.TRACK))
                    playback.playOne(song, searchSource)
                },
                playDeviceSong = { songs, index ->
                    playback.playFrom(songs, index, QueueSource(context.getString(R.string.local_music), PlaybackSourceType.BROWSE, DEVICE_PAGE))
                },
                openSongMenu = app::openSongMenu,
                queueSong = { playback.addToQueue(listOf(it)) },
                openItem = { item ->
                    viewModel.recordEntity(SearchHistoryEntity(item.browseId, item.title, item.subtitle, item.thumbnailUrl, item.type.entityType))
                    open(item)
                },
                openItemMenu = { item ->
                    if (item.type != BrowseType.ARTIST) app.openBrowseMenu(BrowseTarget(item.browseId, item.title, item.subtitle, item.thumbnailUrl, item.type))
                },
                openHistory = { entry ->
                    if (entry.entityType == EntityType.TRACK) playback.playOne(Song(entry.id, entry.title, entry.subtitle, entry.artworkUrl), searchSource)
                    else viewModel.openDetail(entry.id, entry.title, entry.subtitle, entry.artworkUrl)
                },
                removeHistory = viewModel::removeSearch,
                clearHistory = viewModel::clearSearchHistory,
                openMood = { mood ->
                    viewModel.openMoodGenre(mood)
                    app.navigator.push(AppRoute.Mood(mood))
                },
            ),
            currentSong = player.song,
            isPlaying = player.isPlaying,
            listState = listState,
            scrollReset = scrollReset,
            focusRequested = app.searchFocusRequested,
            onFocusHandled = { app.searchFocusRequested = false },
            contentPadding = PagePadding,
        )
    }
}

private val BrowseType.entityType: EntityType
    get() = when (this) {
        BrowseType.ALBUM -> EntityType.ALBUM
        BrowseType.ARTIST -> EntityType.ARTIST
        BrowseType.PLAYLIST -> EntityType.PLAYLIST
        BrowseType.OTHER -> EntityType.OTHER
    }

@Composable
internal fun RoutePage(app: AppState, route: AppRoute, player: PlayerState) {
    val viewModel = app.viewModel
    val back: () -> Unit = { app.back() }
    val historyTitle = stringResource(R.string.history)
    Column {
        when (route) {
            AppRoute.History -> {
                val state by viewModel.history.collectAsStateWithLifecycle()
                PageTopBar(historyTitle, onBack = back)
                HistoryScreen(
                    state = state,
                    listState = rememberLazyListState(),
                    currentSong = player.song,
                    isPlaying = player.isPlaying,
                    onSongClick = { songs, index -> app.playback.playFrom(songs, index, QueueSource(historyTitle, PlaybackSourceType.HISTORY)) },
                    onSongMenu = { app.sheet = Sheet.SongMenu(it, inHistory = true) },
                    onSongSwipe = { app.playback.addToQueue(listOf(it)) },
                    onRetry = viewModel::loadHistory,
                    contentPadding = PagePadding,
                )
            }
            AppRoute.Downloads -> {
                PageTopBar(stringResource(R.string.downloads), onBack = back)
                DownloadsScreen(onCleared = back, contentPadding = PagePadding)
            }
            is AppRoute.ArtistShelf -> {
                PageTopBar(route.shelf.title, onBack = back)
                ShelfGridPage(
                    items = route.shelf.items,
                    gridState = rememberLazyGridState(),
                    onItemClick = { app.openOrPlay(it, QueueSource(route.shelf.title, PlaybackSourceType.BROWSE, route.browseId)) },
                    onItemLongPress = app::openMenu,
                    contentPadding = PagePadding,
                )
            }
            is AppRoute.Mood -> {
                val state by viewModel.moodGenreShelves.collectAsStateWithLifecycle()
                PageTopBar(route.mood.title, onBack = back)
                MoodPage(
                    state = state,
                    listState = rememberLazyListState(),
                    onItemClick = { app.openOrPlay(it, QueueSource(route.mood.title, PlaybackSourceType.EXPLORE, route.mood.browseId)) },
                    onItemLongPress = app::openMenu,
                    onRetry = { viewModel.openMoodGenre(route.mood) },
                    contentPadding = PagePadding,
                )
            }
            AppRoute.Settings -> {
                val signedIn by viewModel.signedIn.collectAsStateWithLifecycle()
                val account by viewModel.account.collectAsStateWithLifecycle()
                val channel by viewModel.selectedChannelName.collectAsStateWithLifecycle()
                PageTopBar(stringResource(R.string.settings), onBack = back)
                SettingsScreen(
                    signedIn = signedIn,
                    account = account,
                    channelName = channel,
                    onSignIn = { app.webSession = WebSessionMode.SIGN_IN },
                    onSwitchChannel = app::openAccounts,
                    onSignOut = { viewModel.signOut() },
                    onAppLanguage = { app.sheet = Sheet.AppLanguage },
                    onTranslationLanguage = { app.sheet = Sheet.TranslationLanguage },
                    onCrashReports = { app.navigator.push(AppRoute.CrashReports) },
                    contentPadding = PagePadding,
                )
            }
            AppRoute.CrashReports -> {
                PageTopBar(stringResource(R.string.crash_reports), onBack = back)
                CrashReportsScreen(contentPadding = PagePadding)
            }
        }
    }
}

/** An album, playlist, artist or folder page — or the playlist's songs with handles, while they are being moved. */
@Composable
internal fun ReleasePage(app: AppState, page: DetailPage, player: PlayerState) {
    val viewModel = app.viewModel
    val reorder = app.reorder?.takeIf { it.playlist.browseId == page.browseId }
    if (reorder != null) {
        return ReorderPlaylistPage(
            entries = reorder.entries,
            saving = reorder.saving,
            onSave = { app.saveReorder(reorder, it) },
            onClose = { app.reorder = null },
            contentPadding = PagePadding,
        )
    }
    val signedIn by viewModel.signedIn.collectAsStateWithLifecycle()
    val sorts by AppSettings.detailSongSorts.collectAsStateWithLifecycle()
    val isFolder = page.browseId == DOWNLOADS_PAGE || page.browseId == DEVICE_PAGE
    val isArtist = page.type == BrowseType.ARTIST
    val source = QueueSource(page.title, PlaybackSourceType.BROWSE, page.browseId)
    // An album's rows do not say which album they are on.
    fun onAlbum(song: Song) = if (page.type == BrowseType.ALBUM) song.copy(albumName = song.albumName ?: page.title) else song
    fun play(songs: List<Song>, index: Int) = app.playPage(page, source, songs, index, ::onAlbum)
    DetailScreen(
        page = page,
        actions = DetailActions(
            back = { app.back() },
            playSong = ::play,
            openSongMenu = { app.openSongMenu(onAlbum(it)) },
            queueSong = { app.playback.addToQueue(listOf(onAlbum(it))) },
            play = { app.playback.playAll(it, shuffled = false, ::play) },
            shuffle = { app.playback.playAll(it, shuffled = true, ::play) },
            openItem = { app.openOrPlay(it, source) },
            openItemMenu = app::openMenu,
            showAll = { app.navigator.push(AppRoute.ArtistShelf(page.browseId, it)) },
            openArtist = app::openArtist,
            addSuggested = { viewModel.addSuggestedSong(page.browseId, it) },
            toggleLibrary = { viewModel.toggleLibrary(page.browseId) }.takeIf { signedIn },
            toggleSubscription = { viewModel.toggleSubscription(page.browseId) }.takeIf { signedIn },
            sort = {
                val songs = (page.songs as? UiState.Success)?.data.orEmpty()
                app.sheet = if (isFolder) Sheet.FolderSort(page.browseId) else Sheet.SongSort(page.browseId, songs.any { it.trackNumber != null })
            }.takeUnless { isArtist },
            share = { app.share("https://music.youtube.com/channel/${page.browseId}", page.title) }
                .takeIf { isArtist && page.browseId.startsWith("UC") },
            more = { songs: List<Song> ->
                app.openBrowseMenu(
                    BrowseTarget(page.browseId, page.title, page.subtitle, page.thumbnailUrl, page.type, songs.map(::onAlbum), fromCard = false),
                )
            }.takeUnless { isArtist || isFolder },
        ),
        listState = rememberLazyListState(),
        songSort = sorts[page.browseId] ?: SongSort.DEFAULT,
        currentSong = player.song,
        isPlaying = player.isPlaying,
        contentPadding = PagePadding,
        folder = if (isFolder) phoneFolder(app, page) else null,
        extraActions = { DownloadsButton { app.navigator.push(AppRoute.Downloads) } },
    )
}

/** The tabs and picking of the downloads page, or of the phone's own music. */
@Composable
private fun phoneFolder(app: AppState, page: DetailPage): LocalFolder {
    val context: Context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val downloads = page.browseId == DOWNLOADS_PAGE
    val sort by (if (downloads) AppSettings.downloadedMusicSort else AppSettings.localMusicSort).collectAsStateWithLifecycle()
    val records by Downloads.collections.collectAsStateWithLifecycle()
    val playlists by OfflinePlaylists.playlists.collectAsStateWithLifecycle()
    val songs = (page.songs as? UiState.Success)?.data.orEmpty()
    val state = rememberSaveable(saver = LocalFolderState.Saver) { LocalFolderState() }
    return LocalFolder(
        state = state,
        sort = sort,
        tabs = if (downloads) LocalFolderTab.DOWNLOADS else LocalFolderTab.DEVICE,
        onOpenGroup = app.viewModel::openLocalGroup,
        onGroupMenu = {
            app.openBrowseMenu(BrowseTarget(it.browseId, it.title, it.subtitle, it.thumbnailUrl, it.type, it.songs, downloadId = it.downloadId))
        },
        collections = remember(songs, records, downloads) { if (downloads) Downloads.collectionsAmong(songs) else emptyList() },
        playlists = remember(playlists, downloads) { if (downloads) emptyList() else playlists.map { it.toGroup() } },
        onNewPlaylist = { app.sheet = Sheet.NewDevicePlaylist() }.takeUnless { downloads },
        onDelete = if (!downloads) null else {
            { picked -> scope.launch { picked.forEach { Downloads.delete(context, it.videoId) } } }
        },
    )
}

/**
 * Plays [songs] off [page] from [index]. A long playlist loads as it is played,
 * from wherever the page itself had got to — unless its rows were sorted or
 * searched into an order the rest of it would not carry on in.
 */
private fun AppState.playPage(page: DetailPage, source: QueueSource, songs: List<Song>, index: Int, mark: (Song) -> Song) {
    val tapped = songs.getOrNull(index)?.contextEntryKey() ?: return
    val pageKeys = (page.songs as? UiState.Success)?.data.orEmpty().map { it.contextEntryKey() }
    val inOrder = (page.type == BrowseType.ALBUM || page.type == BrowseType.PLAYLIST) &&
        tapped in pageKeys && inPageOrder(songs.map { it.contextEntryKey() }, pageKeys)
    val latest = if (inOrder) viewModel.takePlaybackContext(page.browseId) else null
    val queue = (latest?.songs as? UiState.Success)?.data.orEmpty().ifEmpty { songs }.map(mark)
    val start = queue.indexOfFirst { it.contextEntryKey() == tapped }.takeIf { it >= 0 } ?: index
    playback.playFrom(queue, start, source, bounded = inOrder, continuation = latest?.continuation ?: page.continuation)
}

/** Whether [shown] runs in the same order as [page], with or without rows left out. */
internal fun inPageOrder(shown: List<String>, page: List<String>): Boolean {
    val rest = page.iterator()
    return shown.all { key -> rest.asSequence().any { it == key } }
}
