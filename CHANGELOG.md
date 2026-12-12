# Changelog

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
