package com.music.bitchord.data.settings

import com.music.bitchord.ui.components.VideoThumbnails
import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.media3.common.Player
import com.music.bitchord.auth.AuthStore
import com.music.bitchord.auth.RetiredServices
import com.music.bitchord.data.innertube.StreamResolver
import com.music.bitchord.data.lyrics.LyricsSource
import kotlinx.coroutines.flow.MutableStateFlow


enum class ThemeMode {
    SYSTEM, LIGHT, DARK
}

/** Stable persisted ordering for each on-device music library. */
enum class LocalMusicSort {
    TITLE_ASC,
    TITLE_DESC,
    DATE_ADDED,
    DATE_MODIFIED,
}

/**
 * Ordering for the track list on an album or playlist page — the same idea as
 * the Downloads folder's sort, with a date option for the one thing a
 * catalogue row can still be dated by: the position it sits at. A playlist's
 * running order is the order songs were added in — YouTube Music appends each
 * addition at the foot — so read backwards it *is* a date order, newest first.
 * DetailScreen.kt holds the sort itself. Persisted app-wide rather than per
 * page: one choice, kept until the user makes another.
 */
enum class SongSort {
    DEFAULT,

    /**
     * By the file's own track-number tag — only offered on a page whose rows
     * carry one, which in practice means an album off the device's files.
     */
    TRACK_NUMBER,
    TITLE_ASC,
    TITLE_DESC,
    DATE_ADDED_ASC,
    DATE_ADDED_DESC,
}

/**
 * App settings, backed by SharedPreferences and exposed as flows.
 *
 * PlaybackService runs in the same process as the UI, so it observes these
 * same flows and applies changes to the live ExoPlayer instance immediately —
 * no restart, no rebinding.
 */
object AppSettings {

    private lateinit var prefs: SharedPreferences

    /** Streaming quality, one per kind of connection, so mobile data can be capped on its own. */
    val audioQualityWifi = MutableStateFlow(AudioQuality.HIGH)
    val audioQualityCellular = MutableStateFlow(AudioQuality.HIGH)

    /**
     * Refuse to start a download while the connection charges for data.
     *
     * Metered rather than literally-Wi-Fi, the same test [effectiveAudioQuality]
     * makes, because the thing worth protecting is the bill and not the radio: a
     * tethered hotspot is Wi-Fi that costs money, and an unmetered home
     * connection is worth using whether or not it arrives over Wi-Fi.
     *
     * On by default: a download is always the best audio there is, and of the
     * two ways to get this wrong — silently overspending a data plan, or
     * refusing with a sentence naming the switch that would allow it — only the
     * second is recoverable by the person it happens to.
     */
    val wifiOnlyDownloads = MutableStateFlow(true)

    /** Whether the active network charges for data. `null` while offline. */
    val meteredConnection = MutableStateFlow<Boolean?>(null)

    /**
     * Level every track to the same loudness, using YouTube's own
     * normalization figure for it — see
     * [com.music.bitchord.playback.PlaybackService.applyVolume].
     *
     * On by default: the gap between a 1980s CD transfer and a modern master is
     * routinely fifteen decibels, so the volume that suits one track hurts at
     * the next.
     */
    val loudnessNormalization = MutableStateFlow(true)

    /**
     * The listener's word that their YouTube account has Premium, and that
     * YouTube playback should take the signed-in route that reaches Premium's
     * ~256kbps Opus (itag 774) instead of the anonymous 251 — the route
     * age-restricted tracks already take. See
     * [InnerTubeXResolver.extract][com.music.bitchord.data.innertube.InnerTubeXResolver.extract].
     *
     * Off by default and asked rather than detected: nothing InnerTubeX
     * exposes confirms the entitlement, and claiming it for an account
     * without Premium only costs that account the faster anonymous route.
     */
    val youtubePremiumAudio = MutableStateFlow(false)

    val themeMode = MutableStateFlow(ThemeMode.SYSTEM)

    /** Keep playing similar music once the queue runs out. */
    val autoplay = MutableStateFlow(true)

    /** Whether the queue is held in shuffled order (Mix button). */
    val shuffleEnabled = MutableStateFlow(false)

    /** Repeat mode for the player — Off, All, or One. */
    val repeatMode = MutableStateFlow(Player.REPEAT_MODE_OFF)

    /** Show Shuffle and Repeat buttons directly alongside playback buttons in player. */
    val showDirectQueueControls = MutableStateFlow(false)

    /** Manual Eco & Battery Saver toggle. */
    val ecoMode = MutableStateFlow(false)

    /** System PowerManager Battery Saver active flag synced from BitChordApplication. */
    val systemPowerSaveActive = MutableStateFlow(false)

    /** True when battery saver is on, here or for the whole phone. Blur, motion and blending all stop for it. */
    val effectiveEcoMode = MutableStateFlow(false)

    val effectiveAnimatedLyricsBackdrop = MutableStateFlow(true)

    /**
     * Whether the welcome page (YouTube sign-in) has been through. Absent
     * rather than true for anyone updating from a build that had none, so they
     * get it once too.
     */
    val onboardingComplete = MutableStateFlow(false)

    /** Hides the volume slider on the main player, leaving the rest of the layout to reflow. */
    val hideVolumeBar = MutableStateFlow(false)

    /** Hides the device status bar (clock, battery, notifications) while the main player is open. */
    val hideStatusBarInPlayer = MutableStateFlow(false)

    /** Hides the "Playing from" / "Played by" caption at the top of the main player. */
    val hideSongStatus = MutableStateFlow(false)

    /** Hides the lyrics preview strip on the main and mini player screens. */
    val hideLyricsPreview = MutableStateFlow(false)

    /** Draws the BitChord mark at the top of a shared lyrics card. */
    val lyricsCardLogo = MutableStateFlow(true)

    val showQueueHistory = MutableStateFlow(false)

    /** Real backdrop-sampled glass (blur, lens refraction) on the floating nav bar, Android 12+ only. */
    val liquidGlass = MutableStateFlow(false)

    /**
     * Frosts the glass instead of refracting it, for phones the lens shader is too
     * much for: the bar's rim, shadow, tint and motion all stay. A Liquid Glass
     * option, honoured only while [liquidGlass] is on.
     */
    val glassPerformance = MutableStateFlow(false)

    /**
     * Blurs what scrolls under the status bar and the top controls, easing out
     * just below them, instead of fading it to the page colour. A Liquid Glass
     * option, honoured only while [liquidGlass] is on. Off by default: it costs
     * frames. Reduce dynamic blur overrides it.
     */
    val progressiveBlur = MutableStateFlow(false)

    /** Blurs unfocused lyric lines, keeping the active line sharp. */
    val lyricsBlur = MutableStateFlow(true)

    /** Positive values delay synced lyrics; negative values bring them forward. */
    val lyricsOffsetMs = MutableStateFlow(0)

    /** Per-song manual lyrics timing overrides (`videoId -> offsetMs`), capped at 250 entries. */
    val songLyricsOffsets = MutableStateFlow<Map<String, Int>>(emptyMap())

    /** Font size preset in the expanded player lyrics screen. */
    val lyricsFontSize = MutableStateFlow(LyricsFontSize.DEFAULT)

    /** Horizontal alignment mode in the expanded player lyrics screen. */
    val lyricsTextAlignment = MutableStateFlow(LyricsTextAlignment.AUTO)

    /**
     * Which language the lyrics translate button translates *into*.
     *
     * Blank — the default — means "whatever the app is set to", and is stored
     * as blank rather than resolved once: someone who has never touched this
     * has expressed no preference, and switching the app to Spanish should
     * carry their lyrics with it rather than leaving them on the English they
     * happened to be reading the day the setting was written.
     */
    val translationLanguage = MutableStateFlow("")

    /**
     * Blows the player's cover art out to a full-bleed banner running off the
     * top of the screen, rather than sitting it in a square card.
     *
     * The treatment motion artwork has always had, applied to still sleeves too.
     * Off restores the card: the sleeve keeps its corners, its shadow and its
     * shrink-while-paused, and only a clip goes full-bleed. Phones only either
     * way — see the hero notes in
     * [NowPlayingScreen][com.music.bitchord.ui.player.NowPlayingScreen].
     */
    val fullBleedArtwork = MutableStateFlow(true)

    /**
     * The album and playlist page's answer to [fullBleedArtwork]: the sleeve
     * runs edge to edge off the top of the screen and dissolves into the page
     * colour, instead of sitting framed in the middle. Everything under it —
     * the page colour, title, credit and buttons — stays as it is. Off by
     * default, the framed sleeve being the page's own look.
     */
    val fullBleedDetailArtwork = MutableStateFlow(false)

    /** Shows the track's total duration at the end of the player scrubber. */
    val showTotalDuration = MutableStateFlow(false)

    /**
     * What the main player stands on below the artwork.
     *
     * [PlayerTheme.DEFAULT] because that is the look people asked to have back,
     * and because the alternatives each give something up: see
     * [ArtworkMesh][com.music.bitchord.ui.player.ArtworkMesh] for what
     * [PlayerTheme.LEGACY]'s quantiser does to a cover that is nine-tenths black
     * with a red stripe (a red screen), and
     * [ArtworkMeshBackdrop][com.music.bitchord.ui.player.ArtworkMeshBackdrop] for
     * its cost (blobs that drift are a full-screen blur redrawn while they move,
     * where a mesh is drawn once per track and then composited).
     */
    val playerTheme = MutableStateFlow(PlayerTheme.DEFAULT)

    /** Restores the expanded player to the surface the listener left open. */
    val lastPlayerScreen = MutableStateFlow(LastPlayerScreen.MAIN)

    /**
     * Time-synced lyrics on the player, lit up as they are sung.
     *
     * On by default — it is most of the point of the player screen — but it
     * reaches third-party lyric databases for every track played, so it stays
     * a switch, and [lyricsSources] narrows which of them get asked.
     */
    val syncedLyrics = MutableStateFlow(true)

    /** The databases [syncedLyrics] may ask. Empty is the same as off. */
    val lyricsSources = MutableStateFlow(LyricsSource.offered.toSet())

    /**
     * The order [lyricsSources] are asked in — see [LyricsRepository][com.music.bitchord.data.lyrics.LyricsRepository]:
     * every enabled source is asked at once, but a higher-priority one still
     * pending is never preempted by a lower one that happened to answer first.
     * Reordered from Settings, so this is a full permutation of
     * [LyricsSource.offered] rather than a subset — enabling and ordering are
     * independent choices.
     */
    val lyricsSourceOrder = MutableStateFlow<List<LyricsSource>>(LyricsSource.offered)

    /** Global preferred provider pinned to the front of lookups, or null for automatic order. */
    val preferredLyricsProvider = MutableStateFlow<LyricsSource?>(null)

    /** Per-song manually chosen lyrics providers (`videoId -> LyricsSource`), persisted in prefs. */
    val songLyricsProviders = MutableStateFlow<Map<String, LyricsSource>>(emptyMap())

    /**
     * Off, the highest-priority source to answer at all is taken as the
     * lyrics, word-synced or not. On, a merely line-synced answer is held as
     * a fallback while the rest of [lyricsSourceOrder] is still checked for a
     * word-synced one — worth the extra network calls to some, not to others,
     * which is why it defaults off rather than being how [LyricsRepository]
     * always behaved.
     */
    val prioritizeSyllableSync = MutableStateFlow(false)

    /** Disk budget for cached audio. [AudioCache][com.music.bitchord.playback.AudioCache] evicts past it. */
    val audioCacheLimitBytes = MutableStateFlow(DEFAULT_CACHE_LIMIT_BYTES)

    // ── Library ─────────────────────────────────────────────────────────────

    val localMusicSort = MutableStateFlow(LocalMusicSort.TITLE_ASC)
    val downloadedMusicSort = MutableStateFlow(LocalMusicSort.TITLE_ASC)
    val localMusicViewType = MutableStateFlow(LibraryViewType.LIST)
    val downloadedMusicViewType = MutableStateFlow(LibraryViewType.LIST)
    /** Layout used by the Recents shelf on Play; compact tracks are the default. */
    val librarySort = MutableStateFlow(LibrarySort.DEFAULT)

    /**
     * Each album/playlist page's track-list order, keyed by browse id —
     * Spotify-style, every page keeps its own. A page never touched reads as
     * [SongSort.DEFAULT].
     */
    val detailSongSorts = MutableStateFlow<Map<String, SongSort>>(emptyMap())

    /** Empty means every MediaStore folder; otherwise this is a persisted SAF tree URI. */
    val localMusicFolderUri = MutableStateFlow("")

    /**
     * Browse ids of the playlists pinned to the top of the Library tab, in the
     * order they were pinned.
     *
     * A [List] rather than a [Set]: pin order is part of what a pin means here —
     * the whole point is a small, hand-picked front row, and a set would leave
     * that order to hash iteration. Capped at [MAX_PINNED_PLAYLISTS] by
     * [togglePinnedPlaylist], the only way this is ever written.
     */
    val pinnedPlaylists = MutableStateFlow<List<String>>(emptyList())

    /** How many playlists [pinnedPlaylists] can hold at once. */
    const val MAX_PINNED_PLAYLISTS = 5



    /** The ceiling that applies to a stream started right now. */
    val effectiveAudioQuality: AudioQuality
        get() = if (meteredConnection.value == true) audioQualityCellular.value else audioQualityWifi.value

    /**
     * Whether a download may start on the connection in hand.
     *
     * A null [meteredConnection] means there is no active network, and that is
     * deliberately allowed through: a download with nothing to download over
     * fails on the network and says so, which is true, where refusing it here
     * would blame a Wi-Fi setting for an outage.
     */
    val downloadsAllowedNow: Boolean
        get() = !wifiOnlyDownloads.value || meteredConnection.value != true

    /**
     * [authStore] is the application's own, passed in rather than opened again:
     * each open of the encrypted store is a keystore round trip, and a second
     * one here was a measurable slice of cold start.
     */
    fun init(context: Context, authStore: AuthStore) {
        prefs = context.getSharedPreferences("bitchord_settings", Context.MODE_PRIVATE)
        authStore.eraseRetiredServices(context, prefs)
        com.music.bitchord.data.LocalPlaylistStore.init(context)
        com.music.bitchord.data.OfflinePlaylists.init(
            context,
            likedTitle = context.getString(com.music.bitchord.R.string.auto_liked),
        )
        readAll()
        watchConnection(context)
    }

    /**
     * Re-reads every setting off disk.
     *
     * The one caller is an import ([Backup][com.music.bitchord.data.stats.Backup]),
     * which writes the whole preference file underneath these flows. Nothing
     * else in the app changes a preference without going through the setter
     * beside it, so nothing else has a reason to ask.
     *
     * Deliberately not re-registering the network callback: that watches the
     * device, not the preferences, and a second one would have both firing.
     */
    fun reload() {
        if (!this::prefs.isInitialized) return
        readAll()
    }

    private fun readAll() {
        migrateSingleQuality()
        audioQualityWifi.value = readQuality(KEY_QUALITY_WIFI)
        audioQualityCellular.value = readQuality(KEY_QUALITY_CELLULAR)
        wifiOnlyDownloads.value = prefs.getBoolean(KEY_WIFI_ONLY_DOWNLOADS, true)
        loudnessNormalization.value = prefs.getBoolean(KEY_LOUDNESS_NORMALIZATION, true)
        youtubePremiumAudio.value = prefs.getBoolean(KEY_YOUTUBE_PREMIUM_AUDIO, false)
        themeMode.value = themeModeOf(prefs.getString(KEY_THEME, null))
        autoplay.value = prefs.getBoolean(KEY_AUTOPLAY, true)
        shuffleEnabled.value = prefs.getBoolean(KEY_SHUFFLE_ENABLED, false)
        repeatMode.value = prefs.getInt(KEY_REPEAT_MODE, Player.REPEAT_MODE_OFF)
        ecoMode.value = prefs.getBoolean(KEY_ECO_MODE, false)
        onboardingComplete.value = prefs.getBoolean(KEY_ONBOARDING_COMPLETE, false)
        lyricsCardLogo.value = prefs.getBoolean(KEY_LYRICS_CARD_LOGO, true)
        VideoThumbnails.square = true
        lyricsOffsetMs.value = prefs.getInt(KEY_LYRICS_OFFSET_MS, 0)
            .coerceIn(MIN_LYRICS_OFFSET_MS, MAX_LYRICS_OFFSET_MS)
        songLyricsOffsets.value = readSongLyricsOffsets()
        lyricsFontSize.value = runCatching {
            LyricsFontSize.valueOf(prefs.getString(KEY_LYRICS_FONT_SIZE, null) ?: LyricsFontSize.DEFAULT.name)
        }.getOrDefault(LyricsFontSize.DEFAULT)
        lyricsTextAlignment.value = runCatching {
            LyricsTextAlignment.valueOf(prefs.getString(KEY_LYRICS_ALIGNMENT, null) ?: LyricsTextAlignment.AUTO.name)
        }.getOrDefault(LyricsTextAlignment.AUTO)
        translationLanguage.value = prefs.getString(KEY_TRANSLATION_LANGUAGE, "").orEmpty()
        lastPlayerScreen.value = runCatching {
            LastPlayerScreen.valueOf(
                prefs.getString(KEY_LAST_PLAYER_SCREEN, null) ?: LastPlayerScreen.MAIN.name,
            )
        }.getOrDefault(LastPlayerScreen.MAIN)
        songLyricsProviders.value = readSongLyricsProviders()
        audioCacheLimitBytes.value = nearestCacheLimit(prefs.getLong(KEY_CACHE_LIMIT, DEFAULT_CACHE_LIMIT_BYTES))
        localMusicSort.value = readLocalMusicSort(KEY_LOCAL_MUSIC_SORT)
        downloadedMusicSort.value = readLocalMusicSort(KEY_DOWNLOADED_MUSIC_SORT)
        localMusicViewType.value = readLibraryViewType(KEY_LOCAL_MUSIC_VIEW_TYPE)
        downloadedMusicViewType.value = readLibraryViewType(KEY_DOWNLOADED_MUSIC_VIEW_TYPE)
        librarySort.value = prefs.getString(KEY_LIBRARY_SORT, null)
            ?.let { saved -> LibrarySort.entries.firstOrNull { it.name == saved } }
            ?: LibrarySort.DEFAULT
        detailSongSorts.value = readDetailSongSorts()
        localMusicFolderUri.value = prefs.getString(KEY_LOCAL_MUSIC_FOLDER_URI, "").orEmpty()
        pinnedPlaylists.value = readPinnedPlaylists()
        updateEffectiveEcoSettings()
    }

    /**
     * True the first time this is called after [currentVersionCode] rises above
     * whatever was last recorded — i.e. once per update, on the first launch
     * after it installs. A fresh install has nothing to compare against, so
     * the very first call seeds the stored value from [currentVersionCode]
     * rather than reporting an update.
     *
     * BitChord ships sideloaded (see [com.music.bitchord.data.AppUpdateChecker]),
     * so installing a new APK over the old one is the only "update" there is —
     * app data, this pref included, survives it exactly like a Play Store
     * update. Call once per process start, before anything reads a cache that
     * an update should invalidate.
     */
    fun consumeVersionUpdate(currentVersionCode: Int): Boolean {
        val last = prefs.getInt(KEY_LAST_VERSION_CODE, currentVersionCode)
        if (last != currentVersionCode) {
            prefs.edit().putInt(KEY_LAST_VERSION_CODE, currentVersionCode).apply()
        }
        return currentVersionCode > last
    }

    /**
     * A ceiling saved when there was only one applies to both connections.
     * Someone who picked Low to protect a data plan would not thank us for
     * quietly putting Wi-Fi *and* mobile back on High.
     */
    private fun migrateSingleQuality() {
        val legacy = prefs.getString(KEY_QUALITY_LEGACY, null) ?: return
        prefs.edit()
            .putString(KEY_QUALITY_WIFI, legacy)
            .putString(KEY_QUALITY_CELLULAR, legacy)
            .remove(KEY_QUALITY_LEGACY)
            .apply()
    }

    /** A setting saved by an earlier version, which had two more rungs above Low, reads as High. */
    private fun readQuality(key: String): AudioQuality = audioQualityOf(prefs.getString(key, null))

    internal fun audioQualityOf(stored: String?): AudioQuality =
        if (stored == AudioQuality.LOW.name) AudioQuality.LOW else AudioQuality.HIGH

    /**
     * Track the active network so [effectiveAudioQuality] can answer without
     * touching ConnectivityManager. Stream resolution happens off the main
     * thread mid-playback; a callback keeps that lookup off the hot path and
     * lets the settings page show which ceiling is currently in force.
     */
    private fun watchConnection(context: Context) {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return
        val refresh = {
            meteredConnection.value = runCatching {
                if (manager.activeNetwork == null) null else manager.isActiveNetworkMetered
            }.getOrNull()
        }
        refresh()
        runCatching {
            manager.registerDefaultNetworkCallback(
                object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) = refresh()
                    override fun onLost(network: Network) = refresh()
                    override fun onCapabilitiesChanged(
                        network: Network,
                        capabilities: NetworkCapabilities,
                    ) = refresh()
                },
            )
        }
    }

    fun setAutoplay(value: Boolean) {
        autoplay.value = value
        prefs.edit().putBoolean(KEY_AUTOPLAY, value).apply()
    }

    fun setShuffleEnabled(value: Boolean) {
        shuffleEnabled.value = value
        prefs.edit().putBoolean(KEY_SHUFFLE_ENABLED, value).apply()
    }

    fun setRepeatMode(value: Int) {
        repeatMode.value = value
        prefs.edit().putInt(KEY_REPEAT_MODE, value).apply()
    }

    fun setAudioQualityWifi(value: AudioQuality) {
        audioQualityWifi.value = value
        prefs.edit().putString(KEY_QUALITY_WIFI, value.name).apply()
    }

    fun setAudioQualityCellular(value: AudioQuality) {
        audioQualityCellular.value = value
        prefs.edit().putString(KEY_QUALITY_CELLULAR, value.name).apply()
    }

    fun setWifiOnlyDownloads(value: Boolean) {
        wifiOnlyDownloads.value = value
        prefs.edit().putBoolean(KEY_WIFI_ONLY_DOWNLOADS, value).apply()
    }

    fun setYoutubePremiumAudio(value: Boolean) {
        youtubePremiumAudio.value = value
        prefs.edit().putBoolean(KEY_YOUTUBE_PREMIUM_AUDIO, value).apply()
        // Remembered URLs were picked under the old route; the next play asks again.
        StreamResolver.forgetResolved()
    }

    /** An earlier version's pure-black theme reads as the dark one. */
    internal fun themeModeOf(stored: String?): ThemeMode = when (stored) {
        "AMOLED" -> ThemeMode.DARK
        else -> ThemeMode.entries.firstOrNull { it.name == stored } ?: ThemeMode.SYSTEM
    }

    fun setThemeMode(value: ThemeMode) {
        themeMode.value = value
        prefs.edit().putString(KEY_THEME, value.name).apply()
    }

    fun setEcoMode(value: Boolean) {
        ecoMode.value = value
        updateEffectiveEcoSettings()
        prefs.edit().putBoolean(KEY_ECO_MODE, value).apply()
    }

    fun setSystemPowerSaveActive(value: Boolean) {
        if (systemPowerSaveActive.value == value) return
        systemPowerSaveActive.value = value
        updateEffectiveEcoSettings()
    }

    private fun updateEffectiveEcoSettings() {
        val eco = ecoMode.value || systemPowerSaveActive.value
        effectiveEcoMode.value = eco
        effectiveAnimatedLyricsBackdrop.value = !eco
    }

    fun setOnboardingComplete() {
        onboardingComplete.value = true
        prefs.edit().putBoolean(KEY_ONBOARDING_COMPLETE, true).apply()
    }

    fun setLyricsCardLogo(value: Boolean) {
        lyricsCardLogo.value = value
        prefs.edit().putBoolean(KEY_LYRICS_CARD_LOGO, value).apply()
    }

    fun setLyricsOffsetMs(value: Int) {
        val normalized = value.coerceIn(MIN_LYRICS_OFFSET_MS, MAX_LYRICS_OFFSET_MS)
        if (lyricsOffsetMs.value == normalized) return
        lyricsOffsetMs.value = normalized
        prefs.edit().putInt(KEY_LYRICS_OFFSET_MS, normalized).apply()
    }

    fun effectiveLyricsOffsetMs(songId: String?): Int =
        songId?.let { songLyricsOffsets.value[it] } ?: lyricsOffsetMs.value

    fun setSongLyricsOffsetMs(songId: String, offsetMs: Int?) {
        if (songId.isBlank()) return
        val next = LinkedHashMap(songLyricsOffsets.value)
        if (offsetMs == null) {
            next.remove(songId)
        } else {
            val normalized = offsetMs.coerceIn(MIN_LYRICS_OFFSET_MS, MAX_LYRICS_OFFSET_MS)
            next.remove(songId)
            next[songId] = normalized
            while (next.size > MAX_SONG_LYRICS_OFFSETS) {
                val eldest = next.keys.firstOrNull() ?: break
                next.remove(eldest)
            }
        }
        songLyricsOffsets.value = next
        if (next.isEmpty()) {
            prefs.edit().remove(KEY_SONG_LYRICS_OFFSETS).apply()
        } else {
            val encoded = org.json.JSONObject().apply {
                next.forEach { (id, v) -> put(id, v) }
            }.toString()
            prefs.edit().putString(KEY_SONG_LYRICS_OFFSETS, encoded).apply()
        }
    }

    private fun readSongLyricsOffsets(): Map<String, Int> {
        val raw = prefs.getString(KEY_SONG_LYRICS_OFFSETS, null).orEmpty()
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val obj = org.json.JSONObject(raw)
            val result = LinkedHashMap<String, Int>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                if (id.isNotBlank()) {
                    result[id] = obj.optInt(id, 0).coerceIn(MIN_LYRICS_OFFSET_MS, MAX_LYRICS_OFFSET_MS)
                }
            }
            result
        }.getOrDefault(emptyMap())
    }

    fun setLyricsFontSize(value: LyricsFontSize) {
        lyricsFontSize.value = value
        prefs.edit().putString(KEY_LYRICS_FONT_SIZE, value.name).apply()
    }

    fun setLyricsTextAlignment(value: LyricsTextAlignment) {
        lyricsTextAlignment.value = value
        prefs.edit().putString(KEY_LYRICS_ALIGNMENT, value.name).apply()
    }

    /** Blank restores "follow the app language"; see [translationLanguage]. */
    fun setTranslationLanguage(value: String) {
        translationLanguage.value = value
        prefs.edit().putString(KEY_TRANSLATION_LANGUAGE, value).apply()
    }

    fun setSongLyricsProvider(videoId: String, source: LyricsSource?) {
        if (videoId.isBlank()) return
        val next = LinkedHashMap(songLyricsProviders.value)
        if (source == null || source.hidden) {
            next.remove(videoId)
        } else {
            // Re-insert so LinkedHashMap keeps most recently picked tracks on eviction.
            next.remove(videoId)
            next[videoId] = source
            while (next.size > MAX_SONG_LYRICS_PROVIDERS) {
                val eldestKey = next.entries.firstOrNull()?.key ?: break
                next.remove(eldestKey)
            }
        }
        songLyricsProviders.value = next
        val serialized = next.entries.joinToString("\n") { (id, src) -> "$id=${src.name}" }
        prefs.edit().putString(KEY_SONG_LYRICS_PROVIDERS, serialized).apply()
    }

    private fun readSongLyricsProviders(): Map<String, LyricsSource> {
        val raw = prefs.getString(KEY_SONG_LYRICS_PROVIDERS, null).orEmpty()
        if (raw.isBlank()) return emptyMap()
        val parsed = LinkedHashMap<String, LyricsSource>()
        raw.lineSequence().forEach { line ->
            val sep = line.indexOf('=')
            if (sep <= 0) return@forEach
            val id = line.substring(0, sep)
            val name = line.substring(sep + 1)
            val src = LyricsSource.offered.firstOrNull { it.name == name } ?: return@forEach
            parsed[id] = src
        }
        return parsed
    }

    fun effectiveLyricsPlan(videoId: String?): LyricsLookupPlan = buildEffectiveLyricsPlan(
        enabledSources = lyricsSources.value,
        savedOrder = lyricsSourceOrder.value,
        preferredProvider = preferredLyricsProvider.value,
        rememberedSongProvider = videoId?.let { songLyricsProviders.value[it] },
    )

    fun setLastPlayerScreen(value: LastPlayerScreen) {
        if (lastPlayerScreen.value == value) return
        lastPlayerScreen.value = value
        prefs.edit().putString(KEY_LAST_PLAYER_SCREEN, value.name).apply()
    }

    fun setAudioCacheLimitBytes(value: Long) {
        val limit = nearestCacheLimit(value)
        audioCacheLimitBytes.value = limit
        prefs.edit().putLong(KEY_CACHE_LIMIT, limit).apply()
    }

    /** The smallest of [CACHE_LIMITS_MB] that still holds [value]; the largest for anything past them all. */
    internal fun nearestCacheLimit(value: Long): Long =
        CACHE_LIMITS_MB.map { it * 1024L * 1024 }.let { limits -> limits.firstOrNull { it >= value } ?: limits.last() }

    fun setLoudnessNormalization(value: Boolean) {
        loudnessNormalization.value = value
        prefs.edit().putBoolean(KEY_LOUDNESS_NORMALIZATION, value).apply()
    }

    fun setLocalMusicSort(value: LocalMusicSort) {
        localMusicSort.value = value
        prefs.edit().putString(KEY_LOCAL_MUSIC_SORT, value.name).apply()
    }

    fun setDownloadedMusicSort(value: LocalMusicSort) {
        downloadedMusicSort.value = value
        prefs.edit().putString(KEY_DOWNLOADED_MUSIC_SORT, value.name).apply()
    }

    fun setLibrarySort(value: LibrarySort) {
        librarySort.value = value
        prefs.edit().putString(KEY_LIBRARY_SORT, value.name).apply()
    }

    fun setDetailSongSort(browseId: String, value: SongSort) {
        detailSongSorts.value = detailSongSorts.value + (browseId to value)
        prefs.edit().putString(
            KEY_DETAIL_SONG_SORTS,
            detailSongSorts.value.entries.joinToString(",") { (id, sort) -> "$id=${sort.name}" },
        ).apply()
    }

    fun setLocalMusicViewType(value: LibraryViewType) {
        localMusicViewType.value = value
        prefs.edit().putString(KEY_LOCAL_MUSIC_VIEW_TYPE, value.name).apply()
    }

    fun setDownloadedMusicViewType(value: LibraryViewType) {
        downloadedMusicViewType.value = value
        prefs.edit().putString(KEY_DOWNLOADED_MUSIC_VIEW_TYPE, value.name).apply()
    }

    fun setLocalMusicFolderUri(value: String) {
        localMusicFolderUri.value = value
        prefs.edit().putString(KEY_LOCAL_MUSIC_FOLDER_URI, value).apply()
    }

    private fun readLocalMusicSort(key: String): LocalMusicSort =
        prefs.getString(key, null)
            ?.let { saved -> LocalMusicSort.entries.firstOrNull { it.name == saved } }
            ?: LocalMusicSort.TITLE_ASC

    private fun readLibraryViewType(key: String): LibraryViewType =
        prefs.getString(key, null)
            ?.let { saved -> LibraryViewType.entries.firstOrNull { it.name == saved } }
            ?: LibraryViewType.LIST

    /**
     * Pins or unpins [browseId], returning whether it is pinned afterwards.
     *
     * Pinning past [MAX_PINNED_PLAYLISTS] is refused rather than evicting the
     * oldest pin: a silent swap would mean a playlist someone pinned on purpose
     * disappears from the row without them ever having touched it, the moment
     * they pin a sixth. Unpinning always succeeds.
     */
    fun togglePinnedPlaylist(browseId: String): Boolean {
        val current = pinnedPlaylists.value
        val updated = when {
            browseId in current -> current - browseId
            current.size >= MAX_PINNED_PLAYLISTS -> return false
            else -> current + browseId
        }
        pinnedPlaylists.value = updated
        prefs.edit().putString(KEY_PINNED_PLAYLISTS, updated.joinToString(",")).apply()
        return browseId in updated
    }

    private fun readDetailSongSorts(): Map<String, SongSort> =
        prefs.getString(KEY_DETAIL_SONG_SORTS, null)
            ?.split(",")
            ?.mapNotNull { entry ->
                val id = entry.substringBefore('=', "")
                val sort = SongSort.entries.firstOrNull { it.name == entry.substringAfter('=', "") }
                if (id.isBlank() || sort == null) null else id to sort
            }
            ?.toMap()
            ?: emptyMap()

    private fun readPinnedPlaylists(): List<String> {
        val stored = prefs.getString(KEY_PINNED_PLAYLISTS, null) ?: return emptyList()
        return stored.split(",").filter { it.isNotBlank() }
    }

    // ── Backup ──────────────────────────────────────────────────────────────

    /**
     * Every stored preference, for an export.
     *
     * Read off the preference file wholesale rather than assembled from the
     * flows above, so a setting added in a later build is in the backup the day
     * it is added instead of the day somebody remembers to list it here. What is
     * *left out* is only [DEVICE_LOCAL].
     *
     * No credential is in it: the YouTube cookie never reaches this file. It
     * lives in the encrypted store — see [AuthStore].
     */
    fun exportPrefs(): Map<String, Any?> {
        if (!this::prefs.isInitialized) return emptyMap()
        return prefs.all.filterKeys { it !in DEVICE_LOCAL }
    }

    /**
     * Replaces the preference file with [values] and re-reads it.
     *
     * A replace, not a merge: a partial restore leaves a device holding half of
     * one configuration and half of another, which is the one outcome nobody
     * asked for. Keys in [DEVICE_LOCAL] survive untouched — they were never in the
     * file being restored from.
     */
    fun importPrefs(values: Map<String, Any?>) {
        if (!this::prefs.isInitialized) return
        val kept = prefs.all.filterKeys { it in DEVICE_LOCAL }
        prefs.edit().apply {
            clear()
            val retired = RetiredServices.keysToErase(values.keys)
            val incoming = values.filterKeys { it !in DEVICE_LOCAL && it !in retired }
            (kept + incoming).forEach { (key, value) ->
                when (value) {
                    is Boolean -> putBoolean(key, value)
                    is Int -> putInt(key, value)
                    is Long -> putLong(key, value)
                    is Float -> putFloat(key, value)
                    is String -> putString(key, value)
                    is Set<*> -> putStringSet(key, value.filterIsInstance<String>().toSet())
                    else -> Unit
                }
            }
        }.apply()
        reload()
    }

    /**
     * Preferences that describe *this device* rather than this configuration,
     * and so are neither exported nor overwritten by an import.
     *
     * [Downloads][com.music.bitchord.download.Downloads] keeps its record of
     * what is saved in this same preference file, and that record is a list of
     * files on this phone's storage. Carrying it into a backup would restore a
     * folder full of tracks that are not here; clearing it on import would leave
     * the files on disk with nothing pointing at them, which is worse — the
     * Downloads page would read as empty while the space stayed used.
     */
    private val DEVICE_LOCAL = setOf(
        "downloaded_tracks",
        "downloaded_tracks_metadata",
        "downloaded_collections",
        KEY_LOCAL_MUSIC_FOLDER_URI,
        KEY_LAST_VERSION_CODE,
        KEY_ONBOARDING_COMPLETE,
    )

    /** The song cache sizes on offer. */
    val CACHE_LIMITS_MB = listOf(512, 1024, 3072, 10240)
    const val DEFAULT_CACHE_LIMIT_BYTES = 512L * 1024 * 1024

    const val MIN_LYRICS_OFFSET_MS = -5_000
    const val MAX_LYRICS_OFFSET_MS = 5_000

    private const val KEY_QUALITY_LEGACY = "audio_quality"
    private const val KEY_QUALITY_WIFI = "audio_quality_wifi"
    private const val KEY_QUALITY_CELLULAR = "audio_quality_cellular"
    private const val KEY_WIFI_ONLY_DOWNLOADS = "wifi_only_downloads"
    private const val KEY_LOUDNESS_NORMALIZATION = "loudness_normalization"
    private const val KEY_YOUTUBE_PREMIUM_AUDIO = "youtube_premium_audio"
    private const val KEY_THEME = "theme_mode"
    private const val KEY_AUTOPLAY = "autoplay"
    private const val KEY_SHUFFLE_ENABLED = "shuffle_enabled"
    private const val KEY_REPEAT_MODE = "repeat_mode"
    private const val KEY_CACHE_LIMIT = "audio_cache_limit_bytes"
    private const val KEY_ECO_MODE = "eco_mode"
    private const val KEY_ONBOARDING_COMPLETE = "onboarding_complete"
    private const val KEY_LYRICS_CARD_LOGO = "lyrics_card_logo"
    private const val KEY_LYRICS_OFFSET_MS = "lyrics_offset_ms"
    private const val KEY_SONG_LYRICS_OFFSETS = "song_lyrics_offsets"
    private const val MAX_SONG_LYRICS_OFFSETS = 250
    private const val KEY_LYRICS_FONT_SIZE = "lyrics_font_size"
    private const val KEY_LYRICS_ALIGNMENT = "lyrics_alignment"
    private const val KEY_TRANSLATION_LANGUAGE = "translation_language"
    private const val KEY_LAST_PLAYER_SCREEN = "last_player_screen"
    private const val KEY_SONG_LYRICS_PROVIDERS = "song_lyrics_providers"
    private const val MAX_SONG_LYRICS_PROVIDERS = 500
    private const val KEY_LOCAL_MUSIC_SORT = "local_music_sort"
    private const val KEY_DOWNLOADED_MUSIC_SORT = "downloaded_music_sort"
    private const val KEY_LIBRARY_SORT = "library_sort"
    private const val KEY_DETAIL_SONG_SORTS = "detail_song_sorts"
    private const val KEY_LOCAL_MUSIC_VIEW_TYPE = "local_music_view_type"
    private const val KEY_DOWNLOADED_MUSIC_VIEW_TYPE = "downloaded_music_view_type"
    private const val KEY_LOCAL_MUSIC_FOLDER_URI = "local_music_folder_uri"
    private const val KEY_PINNED_PLAYLISTS = "pinned_playlists"

    private const val KEY_LAST_VERSION_CODE = "last_version_code"
}

/**
 * Resolved lyrics source plan for a single track lookup: which sources may
 * query the network and in what priority order.
 */
data class LyricsLookupPlan(
    val sources: Set<LyricsSource>,
    val order: List<LyricsSource>,
    val rememberedForSong: LyricsSource?,
)

/**
 * Computes the effective lookup [LyricsLookupPlan] by normalizing [savedOrder],
 * keeping hidden sources out, elevating an enabled [preferredProvider], and
 * placing a track-specific [rememberedSongProvider] first with automatic fallback
 * to the remaining enabled providers.
 */
internal fun buildEffectiveLyricsPlan(
    enabledSources: Set<LyricsSource>,
    savedOrder: List<LyricsSource>,
    preferredProvider: LyricsSource?,
    rememberedSongProvider: LyricsSource?,
): LyricsLookupPlan {
    val preferred = preferredProvider?.takeUnless { it.hidden }
    val remembered = rememberedSongProvider?.takeUnless { it.hidden }
    val baseOrder = LyricsSource.ordered(savedOrder)
    val orderWithPreferred = if (preferred != null) {
        listOf(preferred) + baseOrder.filterNot { it == preferred }
    } else {
        baseOrder
    }
    val finalOrder = if (remembered != null) {
        listOf(remembered) + orderWithPreferred.filterNot { it == remembered }
    } else {
        orderWithPreferred
    }
    val effectiveSources = if (enabledSources.isEmpty()) {
        emptySet()
    } else {
        buildSet {
            enabledSources.filterNotTo(this) { it.hidden }
            preferred?.let(::add)
            remembered?.let(::add)
        }
    }
    return LyricsLookupPlan(
        sources = effectiveSources,
        order = finalOrder,
        rememberedForSong = remembered,
    )
}



