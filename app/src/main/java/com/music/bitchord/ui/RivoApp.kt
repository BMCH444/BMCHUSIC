package com.music.bitchord.ui

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.music.bitchord.R
import com.music.bitchord.auth.WebSessionMode
import com.music.bitchord.data.DEVICE_PAGE
import com.music.bitchord.data.DOWNLOADS_PAGE
import com.music.bitchord.data.LocalGroups
import com.music.bitchord.data.LocalMediaRepository
import com.music.bitchord.data.LocalPlaylistStore
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.DetailPage
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.download.Downloads
import com.music.bitchord.playback.LinkRequest
import com.music.bitchord.playback.MusicLink
import com.music.bitchord.playback.PlayerDeepLink
import com.music.bitchord.playback.PlayerState
import com.music.bitchord.playback.QueueSource
import com.music.bitchord.playback.rememberMediaController
import com.music.bitchord.playback.rememberPlayerState
import com.music.bitchord.ui.components.Backdrop
import com.music.bitchord.ui.components.BottomTab
import com.music.bitchord.ui.components.BottomTabBar
import com.music.bitchord.ui.components.LocalPlayingBarsMotion
import com.music.bitchord.ui.components.LocalStill
import com.music.bitchord.ui.components.MiniPlayer
import com.music.bitchord.ui.components.MiniPlayerActions
import com.music.bitchord.ui.components.NoticeHost
import com.music.bitchord.ui.components.behindGlass
import com.music.bitchord.ui.components.rememberBackdrop
import com.music.bitchord.ui.icons.AppIcons
import com.music.bitchord.ui.navigation.AppDestination
import com.music.bitchord.ui.onboarding.OnboardingScreen
import com.music.bitchord.ui.player.PLAYER_FLING
import com.music.bitchord.ui.player.rememberPlayerSheetState
import com.music.bitchord.ui.theme.SystemBarIcons
import com.music.bitchord.ui.theme.pageLight
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/**
 * The whole app in one window: a page, the mini player and the tabs under it,
 * the player that slides over them, and the sheets that come up over it all.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RivoApp(darkTheme: Boolean, viewModel: MainViewModel = viewModel()) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val downloads = rememberDownloadActions()
    val playerSheet = rememberPlayerSheetState()
    val tab = rememberSaveable { mutableIntStateOf(TAB_HOME) }
    val app = remember { AppState(context, scope, viewModel, downloads, playerSheet, tab) }
    val controller = rememberMediaController()
    val player = rememberPlayerState(controller)
    SideEffect {
        app.playback.controller = controller
        app.playback.player = player
    }
    val signedIn by viewModel.signedIn.collectAsStateWithLifecycle()
    val onboarded by AppSettings.onboardingComplete.collectAsStateWithLifecycle()
    AppEffects(app, onboarded)
    LaunchedEffect(controller) { if (controller != null) followLinks(app, context) }
    SystemBarIcons(dark = !darkTheme && !playerSheet.isOpen)

    val details by viewModel.detailStack.collectAsStateWithLifecycle()
    BackHandler(app.navigator.entries.isNotEmpty() || details.isNotEmpty() || app.tab != TAB_HOME) { app.back() }

    // A sheet types over the page; only a field on the page itself needs the room.
    val typing = WindowInsets.isImeVisible && app.sheet == null
    val lists = List(3) { rememberLazyListState() }
    val lean by AppSettings.effectiveEcoMode.collectAsStateWithLifecycle()
    val backdrop = rememberBackdrop(enabled = !lean)
    val fling = with(LocalDensity.current) { PLAYER_FLING.toPx() }
    CompositionLocalProvider(LocalStill provides lean) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Scaffold(
                modifier = Modifier
                    .drawWithContent { if (!playerSheet.coversPage) drawContent() }
                    // The page steps back as the player comes over it.
                    .graphicsLayer {
                        val scale = 1f - 0.06f * playerSheet.cover
                        scaleX = scale
                        scaleY = scale
                    },
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onBackground,
                contentWindowInsets = WindowInsets(0),
                snackbarHost = { NoticeHost(app.notice) },
                bottomBar = {
                    if (!typing) {
                        FloatingBars(app, player, backdrop, fling) { scope.launch { lists[app.tab].animateToTop() } }
                    }
                },
            ) { bars ->
                CompositionLocalProvider(
                    LocalPlayingBarsMotion provides !playerSheet.isOpen,
                    LocalFloorRoom provides bars.calculateBottomPadding(),
                ) {
                    Pages(
                        app, player, details, lists,
                        Modifier
                            .fillMaxSize()
                            .behindGlass(backdrop)
                            .pageLight()
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                            .then(if (typing) Modifier.imePadding() else Modifier),
                    )
                }
            }
            AppPlayer(app, player)
            AnimatedVisibility(!onboarded, enter = EnterTransition.None, exit = slideOutVertically(tween(420)) { it }) {
                OnboardingScreen(signedIn, onSignIn = { app.webSession = WebSessionMode.SIGN_IN }, onFinish = AppSettings::setOnboardingComplete)
            }
            app.webSession?.let { WebSession(app, it) }
        }
        AppSheets(app)
    }
}

/** The mini player and the tabs, floating over the foot of the page. */
@Composable
private fun FloatingBars(app: AppState, player: PlayerState, backdrop: Backdrop?, fling: Float, onScrollToTop: () -> Unit) {
    val floor = MaterialTheme.colorScheme.background
    val scope = rememberCoroutineScope()
    Box(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(0f to floor.copy(alpha = 0f), 0.5f to floor.copy(alpha = 0.45f), 1f to floor.copy(alpha = 0.92f)))
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.widthIn(max = 600.dp).padding(start = 14.dp, end = 14.dp, bottom = 10.dp)) {
            player.song?.let { song ->
                val signedIn by app.viewModel.signedIn.collectAsStateWithLifecycle()
                MiniPlayer(
                    song = song,
                    isPlaying = player.isPlaying,
                    isLoading = player.isLoading,
                    liked = if (signedIn || song.localUri != null) app.viewModel.likeStatus(song) == LikeStatus.LIKE else null,
                    progress = { if (player.durationMs > 0L) (player.position.positionMs.toFloat() / player.durationMs).coerceIn(0f, 1f) else 0f },
                    actions = MiniPlayerActions(
                        open = app.player::open,
                        playPause = app.playback::playPause,
                        next = { if (player.hasNext) app.playback.next() },
                        previous = app.playback::previous,
                        toggleLike = { app.viewModel.toggleLike(song) },
                        pull = { scope.launch { app.player.dragBy(it) } },
                        letGo = { scope.launch { app.player.letGo(it, fling) } },
                    ),
                    backdrop = backdrop,
                )
                Spacer(Modifier.height(8.dp))
            }
            Tabs(app, backdrop, onScrollToTop)
        }
    }
}

@Composable
private fun Tabs(app: AppState, backdrop: Backdrop?, onScrollToTop: () -> Unit) {
    val tabs = listOf(
        BottomTab(stringResource(R.string.home), AppIcons.Home, AppIcons.HomeFilled),
        BottomTab(stringResource(R.string.search), AppIcons.Search),
        BottomTab(stringResource(R.string.library), AppIcons.Library, AppIcons.LibraryFilled),
    )
    BottomTabBar(
        tabs,
        app.tab,
        onSelect = { index ->
            val onTab = app.tab == index && app.navigator.visibleEntry() == null && app.viewModel.detailStack.value.isEmpty()
            when {
                onTab && index == TAB_SEARCH -> {
                    app.viewModel.onQueryChange("")
                    app.searchFocusRequested = true
                }
                onTab -> onScrollToTop()
                else -> app.openTab(index)
            }
        },
        backdrop = backdrop,
    )
}

/** Glides up a short list; on a long one, jumps most of the way first. */
private suspend fun LazyListState.animateToTop() {
    if (firstVisibleItemIndex > 12) scrollToItem(12)
    animateScrollToItem(0)
}

/** The page on screen, and the slide between one and the next. */
@Composable
private fun Pages(
    app: AppState,
    player: PlayerState,
    details: List<DetailPage>,
    lists: List<LazyListState>,
    modifier: Modifier,
) {
    val entry = app.navigator.visibleEntry(details.size)
    val detail = details.lastOrNull()?.takeIf { entry == null }
    // What each open page remembers of itself, forgotten once it is closed.
    val saved = rememberSaveableStateHolder()
    val seen = remember { mutableSetOf<String>() }
    val open = app.navigator.entries.map { AppDestination.Route(it).key } + details.map { AppDestination.Release(it.browseId).key }
    LaunchedEffect(open) {
        val closed = seen - open.toSet()
        closed.forEach(saved::removeState)
        seen -= closed
    }
    val still = LocalStill.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val depth = open.size
    val lastDepth = remember { mutableIntStateOf(depth) }
    LaunchedEffect(depth) { lastDepth.intValue = depth }
    AnimatedContent(
        targetState = when {
            entry != null -> AppDestination.Route(entry)
            detail != null -> AppDestination.Release(detail.browseId)
            else -> AppDestination.Tab(app.tab)
        },
        contentKey = { it.key },
        transitionSpec = {
            val from = initialState
            val to = targetState
            // The pages are see-through, so the old one has to be gone before the new one shows.
            val gone = fadeOut(tween(PAGE_OUT_MS))
            val shown = fadeIn(tween(PAGE_IN_MS, delayMillis = PAGE_OUT_MS))
            val settle = tween<Float>(PAGE_IN_MS + PAGE_OUT_MS, easing = LinearOutSlowInEasing)
            when {
                still -> EnterTransition.None togetherWith ExitTransition.None
                from is AppDestination.Tab && to is AppDestination.Tab -> {
                    // Tabs lie side by side, in the order of the bar.
                    val side = if ((to.index > from.index) != rtl) 1 else -1
                    (shown + slideInHorizontally(tween(PAGE_IN_MS + PAGE_OUT_MS, easing = LinearOutSlowInEasing)) { side * it / 14 }) togetherWith gone
                }
                // One page opens out of another, and falls back into it.
                depth >= lastDepth.intValue -> (shown + scaleIn(settle, 0.94f)) togetherWith gone
                else -> (shown + scaleIn(settle, 1.05f)) togetherWith (gone + scaleOut(tween(PAGE_OUT_MS), 0.97f))
            }
        },
        label = "page",
        modifier = modifier.fillMaxWidth(),
    ) { destination ->
        when (destination) {
            is AppDestination.Tab -> TabPage(app, destination.index, player, lists[destination.index])
            is AppDestination.Route -> {
                seen += destination.key
                saved.SaveableStateProvider(destination.key) { RoutePage(app, destination.entry.route, player) }
            }
            is AppDestination.Release -> {
                // Kept while it fades out, when the stack has already let go of it.
                val live = details.lastOrNull { it.browseId == destination.browseId }
                var page by remember { mutableStateOf(live) }
                if (live != null) page = live
                seen += destination.key
                saved.SaveableStateProvider(destination.key) { page?.let { ReleasePage(app, it, player) } }
            }
        }
    }
}

private const val PAGE_OUT_MS = 70
private const val PAGE_IN_MS = 230

@Composable
private fun WebSession(app: AppState, mode: WebSessionMode) {
    val viewModel = app.viewModel
    val accounts by viewModel.googleAccounts.collectAsStateWithLifecycle()
    val active by viewModel.activeAccountId.collectAsStateWithLifecycle()
    WebSessionPage(
        mode = mode,
        cookie = accounts.firstOrNull { it.accountId == active }?.cookie.takeIf { mode == WebSessionMode.SWITCH_CHANNEL },
        onSession = { session, onResult ->
            viewModel.onWebSession(session, mode) { accepted ->
                onResult(accepted)
                if (accepted) {
                    app.webSession = null
                    if (mode == WebSessionMode.SIGN_IN) app.openTab(TAB_LIBRARY)
                }
            }
        },
        onClose = { app.webSession = null },
    )
}

/** What happens by itself: notices going away, open pages keeping up with the phone, updates showing up. */
@Composable
private fun AppEffects(app: AppState, onboarded: Boolean) {
    val viewModel = app.viewModel
    LaunchedEffect(app.notice?.id) {
        delay(3_000)
        app.notice = null
    }

    val openPlayer by PlayerDeepLink.pending.collectAsStateWithLifecycle()
    LaunchedEffect(openPlayer) {
        if (!openPlayer) return@LaunchedEffect
        app.player.open()
        PlayerDeepLink.handled()
    }

    val update by viewModel.updateAvailable.collectAsStateWithLifecycle()
    var updateShown by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(update, onboarded) {
        if (update == null || !onboarded || updateShown) return@LaunchedEffect
        updateShown = true
        if (app.sheet == null) app.sheet = Sheet.Update
    }

    val details by viewModel.detailStack.collectAsStateWithLifecycle()
    val page = details.lastOrNull()
    val id = page?.browseId
    LaunchedEffect(id) { if (app.reorder?.playlist?.browseId != id) app.reorder = null }

    val saved by Downloads.saved.collectAsStateWithLifecycle()
    val collections by Downloads.collections.collectAsStateWithLifecycle()
    val devicePlaylists by OfflinePlaylists.playlists.collectAsStateWithLifecycle()
    val deviceFolder by AppSettings.localMusicFolderUri.collectAsStateWithLifecycle()
    val folder = LocalGroups.folderOf(id) ?: id
    LaunchedEffect(id, saved, collections) {
        if (id == null || page.songs is UiState.Loading) return@LaunchedEffect
        if (folder == DOWNLOADS_PAGE || Downloads.recordIdOf(id) != null || LocalPlaylistStore.getPlaylist(id) != null) viewModel.reloadLocalDetail(id)
    }
    LaunchedEffect(id, devicePlaylists) {
        if (id != null && page.songs !is UiState.Loading && OfflinePlaylists.isOfflinePlaylist(id)) viewModel.reloadLocalDetail(id)
    }
    LaunchedEffect(deviceFolder) { if (id != null && folder == DEVICE_PAGE) viewModel.reloadLocalDetail(id) }
}

/** Plays or opens whatever another app, or a tapped link, asked for. */
private suspend fun followLinks(app: AppState, context: Context) {
    val playback = app.playback
    MusicLink.pending.filterNotNull().collect { request ->
        when (request) {
            is LinkRequest.Track -> {
                val song = YtMusicRepository.trackLinks(request.videoId).getOrNull()
                if (song == null) app.notify(R.string.couldnt_open_link)
                else playback.playOne(song, QueueSource(context.getString(R.string.shared_link), PlaybackSourceType.SHARED_LINK, song.videoId))
            }
            is LinkRequest.Page -> {
                app.player.close()
                app.viewModel.openDetail(request.browseId, title = "")
            }
            is LinkRequest.Search -> {
                val found = if (!request.play) null else YtMusicRepository.search(request.query, SearchFilter.SONGS).getOrNull()
                val top = found?.firstNotNullOfOrNull { (it as? SearchResult.Track)?.song }
                if (top != null) {
                    playback.playOne(top, QueueSource(context.getString(R.string.search), PlaybackSourceType.SEARCH))
                } else {
                    app.player.close()
                    app.openTab(TAB_SEARCH)
                    app.viewModel.searchFor(request.query)
                }
            }
            LinkRequest.Resume -> playback.controller?.let { if (it.mediaItemCount > 0) it.play() }
            is LinkRequest.LocalFile -> {
                // Lets the file be played again later, where the other app allows it.
                runCatching { context.contentResolver.takePersistableUriPermission(request.uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                val song = LocalMediaRepository.songFromUri(context, request.uri)
                playback.playFrom(listOf(song), 0, QueueSource(context.getString(R.string.opened_file), PlaybackSourceType.SHARED_LINK, song.localUri))
                app.player.open()
            }
        }
        MusicLink.handled()
    }
}

/** Disliking the song that is playing moves on from it; taking a dislike back does not. */
internal fun shouldSkipAfterDislike(previousStatus: LikeStatus, targetVideoId: String, currentVideoId: String?): Boolean =
    previousStatus != LikeStatus.DISLIKE && targetVideoId == currentVideoId
