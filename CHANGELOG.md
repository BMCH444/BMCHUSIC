# Changelog

## v2.0.0 (`versionCode = 8`)

BMCHUSIC is now **Rivo**: a new name, a new logo and a smaller, simpler app. It installs over 1.4.0 and keeps the account, downloads, playlists and settings.

### Changed
- Every page is rebuilt out of glass: soft lights behind, clear panes in front, and a mini player and tabs that float over the page. Light and dark.
- The player, lyrics, albums and playlists take their colours from the cover.
- Home can be narrowed to one mood from the row at its top.
- The Library is one list with filters, a search, and rows or covers.
- Swipe the mini player sideways to change track, or pull it up to open the player.
- Things move the way they are touched: covers slide with the finger, the player rises with the pull, buttons give and spring back. The battery saver keeps it all still.
- Download, share, sleep timer and queue are one tap away in the player.
- The lyrics video has fewer choices: pick the lines, pick a look, share.
- A backup file now holds the settings only. Older files still import.

### Removed
- Add-ons, JioSaavn and the other extra sources, Listen Together, Replay and listening statistics, Discord, Automix and crossfade, sound effects and the equaliser.
- The output picker, volume bar, pocket lock, queue history and selecting several songs in the queue. The app no longer asks for any Bluetooth permission.
- Sharing lyrics as a picture, and the video's font size and plain colour options.

## v1.4.0 (`versionCode = 7`)

### Added
- **Eco & Battery Saver Mode:** Added **Settings → Battery & performance** with manual Eco toggle and optional **Follow Android Battery Saver** (`PowerManager.ACTION_POWER_SAVE_MODE_CHANGED` live listener). Eco throttles expensive blurs, idle shimmer/reveal animations, and network prefetching to extend battery life and keep devices cool.
- **Sound Effects Studio & A–B Section Loop:** Added **Sound Effects** (`AudioEffectsSheet`) accessible from Settings, the player menu, and the queue header, featuring **Speed** (`0.50x–2.00x`), **Pitch** (`0.50x–2.00x`), stereo Freeverb **Reverb** (`ReverbAudioProcessor` in `DspChain` with limiter integration and bit-perfect bypass), quick presets (*Normal*, *Slowed + Reverb*, *Nightcore*, *Concert Hall*), and **A–B section loop** with scrubber highlight, end-ticks, and tappable `A–B` badge.
- **BMCH Lyrics Video Pro:** Added custom **Photo** (`GALLERY_IMAGE`), **Video** (`GALLERY_VIDEO`), and **Solid color** (`SOLID_COLOR`) backgrounds, background blur and dim sliders, `9:16` Story and `1:1` Square aspect ratio modes, adjustable lyric font scale, Media3 GPU effects pipeline, and BiDi Arabic rendering improvements.
- **Direct Player Queue Controls & Pocket Lock:** Added optional **Shuffle & repeat buttons in player** directly flanking transport controls, plus **Pocket Lock** overlay in the player (`SongActionsMenu` / Now Playing) that blocks accidental screen touches and unlocks cleanly via double-tap.
- **Local Crash Reports & Per-Song Lyrics Timing:** Added local-only `CrashReporter` + **Settings → Miscellaneous → Crash reports** (`CrashReportsScreen`) to view, copy, share, and clear uncaught crash logs offline, plus per-song vs. global **Lyrics timing offset** in `LyricsOffsetSheet`.
- **Lyrics Appearance:** Added **Lyrics text size** (*Small*, *Default*, *Large*, *Extra large*) and **Lyrics alignment** (*Auto*, *Center*) in Settings.
- **Automated Regression Suite:** Added `V14FeaturesAndRegressionTest` covering `ReverbAudioProcessor`, `dspNeedsLimiter`, `AbLoop`, Eco/preset settings, exclusive DAC wake lock gating, metered/Eco cache prefetching, `CrashReporter`, and Lyrics Video Pro configuration.

### Changed & Fixed
- **Full-Bleed Official Logo:** Cropped and rebuilt `Logo.png`, Play Store icon, `bmchusic_logo`, monochrome icon, and splash assets full-bleed across all densities so launchers no longer show an unwanted black frame.
- **Battery, Memory & Playback Stability:** Eliminated idle 150 ms playback-position polling, made the second crossfade `spare` ExoPlayer lazy until crossfade or Automix actually needs it, gated `WAKE_MODE_LOCAL` to active USB/DAP exclusive DAC output, integrated `ComponentCallbacks2.onTrimMemory` image/LRU trimming, and resolved race/cancel bugs in `PlaybackService`, `CrossfadeController`, `BmchLyricsVideoExporter`, `BmchLyricsVideoRenderer`, `BmchLyricsVideoSheet`, `LyricsProvidersScreen` drag reordering, and RTL collapsed header/lyrics transitions.
- **Mini-Player & Nav Pill:** Added horizontal swipe track-skip gesture with rubber-band spring feedback and a zero-recomposition draw-phase bottom progress hairline on both the floating `MiniPlayer` and `GlassNavBar`.
- **21-Locale Parity:** Translated and validated all 66 new app strings and 7 `sharedUi` strings cleanly across every supported locale.

## v1.3.1 (`versionCode = 6`)

### Fixed
- **Startup & Playback Crash Fix:** Isolated per-provider HTTP/network errors in `LyricsRepository.SharedDocuments` inside a supervisor-backed, reference-counted `kotlin.Result` wrapper and switched `LyricsRepository` and `LyricsPlus` from `coroutineScope` to `supervisorScope`, preventing failed or timed-out lyrics mirrors from cancelling sibling lookups or crashing `PlaybackService` / `MainViewModel` on app launch.
- **Concurrent Lookup Race & Caller Guards:** Synchronized in-flight lyrics deduplication in `LyricsRepository.awaitDeduped` so cancelling one caller does not abort a shared request for another, and added cancellation-preserving exception guards around `LyricsRepository.lyrics` calls in `MainViewModel` and `PlaybackService`.
- **Android 12+ Dark-Mode Splash & Upgrade Safety:** Added `values-night-v31/themes.xml` so Android 12+ dark mode inherits the native adaptive splash icon properly, replaced the raw color background layer in `splash_background_legacy.xml` with an explicit `<shape>`, and added `AppIcon.ensureDefaultEnabled` on startup for users upgrading from `v1.2.1` alternate launcher icon aliases.

## v1.3.0 (`versionCode = 5`)

### Added
- **Official BMCHUSIC Logo:** Applied the supplied red/pink/white/black identity verbatim across `Logo.png`, Play Store icon, `bmchusic_logo`, adaptive foreground layers (`mdpi`–`xxxhdpi` safe-zone scaled), splash icon, monochrome notification/in-app vectors, and `README.md`; pruned legacy icon aliases.
- **BMCH Lyrics Video Export:** Added local `9:16` MP4 export (`720p` and `1080p`, `30 FPS` and hardware-capable `60 FPS`) with WYSIWYG live preview, 30-second segment slider + stanza quick-jump chips, animated cover mesh + blurred artwork backdrop, exact `PlayerLyrics` scrolling/word-by-word sweep/lift/glow animations, optional Arabic translation in `Vazirmatn`, optional BMCHUSIC watermark, synced local/downloaded/streamed audio, MediaStore gallery save (`Movies/BMCHUSIC`), system Share, and graceful storage/audio/lyrics/cancellation handling.
- **Lyrics Provider Management:** Added `Settings → Lyrics → Lyrics Providers` (`LyricsProvidersScreen` + `AppRoute.LyricsProviders`) exposing all providers (`lrc.red`, `BiniLyrics`, `BetterLyrics`, `BetterLyrics Portato`, `LyricsPlus`, `Unison`, `YouTube captions`, `YouTube Music`, `KuGou`, `LRCLIB`, `Genius`), global preferred provider selector, drag and arrow priority reordering, individual enable/disable toggles, word-by-word priority toggle, automatic fallback across failures/misses, per-song remembered provider persistence (`KEY_SONG_LYRICS_PROVIDERS`), accurate `ERROR` retry vs `NOT_FOUND` status in the player drawer, 64-entry LRU + in-flight deduplication in `LyricsRepository`, reset-to-defaults, and full 20-locale string support.
- **Automated Tests:** Added `StrictAudioOnlyTest`, `LyricsProviderManagementTest`, and `BmchLyricsVideoExportTest`.

### Changed & Fixed
- **Strict Audio-Only Playback:** Removed YouTube music-video playback surfaces (`MusicVideoPlayer`, `MusicVideoLayout`), InnerTube video extraction, ExoPlayer video decoders (`FfmpegFallbackRenderersFactory` no-op video renderers + `C.TRACK_TYPE_VIDEO` disabled), video quality/toggle settings, and mini-player video previews while enforcing mandatory full-screen upper album artwork, smooth bottom gradient fade, animated cover canvas, and multi-tier YouTube thumbnail fallback (`maxresdefault` → `hq720` → `sddefault` → `hqdefault`).
- **Player & Lyrics Bug Fixes:** Fixed `MainViewModel` not persisting a manually tapped in-flight (`FETCHING`) lyrics provider; ensured `MainActivity` collects `preferredLyricsProvider` and `songLyricsProviders` for live track reloads; removed duplicate imports (`kotlin.math.abs`, `Modifier.clip`) and unused `VersionAudioAligner` / `versionContext` references; synchronized all 40 new strings across all 20 Android string locales cleanly for zero `MissingTranslation` errors.

---

## v1.2.1 (`versionCode = 4`)
- Baseline stable BMCHUSIC release (`backup/stable-v1.2.1` / `v1.2.1` tag).

## v1.2.0 (`versionCode = 3`)
- Added AMOLED Pure Black theme, accent colors, animated lyrics backdrop, home-screen widget polish, and RTL media control fixes.

## v1.1.0 (`versionCode = 2`)
- Added full Arabic localization, Arabic lyrics translation, compact cache sizes (`64 / 128 / 256 MB`), and local `.lrc` support.

## v1.0.0 (`versionCode = 1`)
- Forked from BitChord into standalone phone-focused `com.bmch.bmchusic` release with telemetry removed and independent signing.
