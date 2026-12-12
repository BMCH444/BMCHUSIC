<div align="center">

<img src="Logo.png" alt="BMCHUSIC official app icon" width="180" />

# BMCHUSIC

### iPhone USB development branch

[![License](https://img.shields.io/github/license/BMCH444/BMCHUSIC?style=for-the-badge&labelColor=0d1117)](LICENSE)

</div>

## Install on iPhone

**[Step-by-step USB guide for Linux, Windows and Mac](docs/IOS-USB.md)** · [iPhone builds](https://github.com/BMCH444/BMCHUSIC/actions?query=branch%3Aios)

This branch adds a native SwiftUI app for iOS 16+ in [ios/](ios/). Search for music, import audio files, save favorites and control playback from the Lock Screen. On [Linux](docs/IOS-USB.md#linux), use iloader to sign the IPA and install it over USB. On Windows, use Sideloadly. Mac users can open the Xcode project directly. Free Apple signing normally needs renewal every seven days.

## Android app

> **BMCHUSIC** is a custom, phone-focused audio-only Android music client forked from [BitChord](https://github.com/kushagrasinghx/BitChord) and licensed under the **GNU General Public License v3.0** (`GPL-3.0`).

---

## Android Key Features (`v1.4.0`)
- **Full-Bleed Official BMCHUSIC Visual Identity:** Edge-to-edge custom red/pink/white/black Play + M monogram launcher icons, adaptive icon layers, splash screen branding, and in-app marks with zero black launcher padding.
- **Strict Audio-Only Playback:** Disables YouTube music-video stream decoding and surfaces while showcasing full-screen album artwork with smooth bottom fade blending, dynamic mesh colors, animated cover canvases, and progressive YouTube thumbnail fallback (`maxresdefault -> hq720 -> sddefault -> hqdefault`).
- **Sound Effects Studio & A–B Section Loop:** Live **Speed**, **Pitch**, stereo hall **Reverb** DSP, quick presets (*Normal*, *Slowed + Reverb*, *Nightcore*, *Concert Hall*), and interactive **A–B loop** markers directly in the player.
- **Eco & Battery Saver Mode + Playback Optimizations:** Optional Eco mode (with automatic **Follow Android Battery Saver** support), lazy dual-player allocation, zero idle polling, metered/Eco prefetch throttling, exclusive DAC wake locks, and `onTrimMemory` cache trimming.
- **BMCH Lyrics Video Pro:** Render up to 30-second vertical `9:16` or square `1:1` MP4 clips (`720p` / `1080p`, `30` / device-supported `60 FPS`) locally via Media3 `Transformer` with live WYSIWYG preview, custom Photo/Video/Solid Color backgrounds with blur & dim controls, customizable lyric text scaling, word-by-word animation, optional Arabic translation (`Vazirmatn` + BiDi), optional BMCHUSIC watermark, and synchronized song audio.
- **Lyrics Provider Management & Appearance:** Dedicated **Settings → Lyrics → Lyrics Providers** screen supporting `lrc.red`, `BiniLyrics`, `BetterLyrics`, `BetterLyrics Portato`, `LyricsPlus`, `Unison`, `YouTube captions`, `YouTube Music`, `KuGou`, `LRCLIB`, and `Genius`, with priority reordering, automatic fallback, per-song saved provider memory, per-song lyrics offset timing, plus customizable lyrics text size & center/auto alignment.
- **Player Ergonomics & Diagnostics:** Optional direct Shuffle/Repeat buttons beside transport controls, double-tap **Pocket Lock** touch guard, swipe-to-skip Mini-Player with bottom progress hairline, and offline **Crash reports** viewer (`CrashReporter`).
- **Arabic RTL & Theme Polish:** Full Arabic (`values-ar`) and 21-locale localization with RTL-safe forced-LTR media scrubbers/timelines, AMOLED Pure Black theme, curated accent palettes, Equalizer presets, Automix/crossfade, local `.lrc` lyrics, and single-file Backup & Restore.

## Release Milestones
- **v1.4.0 (`versionCode = 7`):** Full-bleed launcher/brand logo, Eco & Battery Saver mode, Sound Effects (Speed/Pitch/Reverb/A–B Loop), BMCH Lyrics Video Pro (custom photo/video/color backgrounds, blur/dim, `1:1` Square mode), Pocket Lock, Direct Queue Controls, Local Crash Reports, comprehensive QA & battery audit, and full 21-locale parity.
- **v1.3.1 (`versionCode = 6`):** Isolated `SharedDocuments` lyrics network errors, race-condition fixes in `LyricsRepository.awaitDeduped`, Android 12+ dark-mode splash & launcher alias upgrade hardening.
- **v1.3.0 (`versionCode = 5`):** Official BMCHUSIC logo, BMCH Lyrics Video Export (`9:16` MP4 + Arabic translation), strict audio-only playback & mandatory full-screen artwork, Lyrics Provider Management, regression test suite, and multi-locale parity.
- **v1.2.1 (`versionCode = 4`):** Full-screen stability baseline and CI-verified signed release.
- **v1.2.0 (`versionCode = 3`):** AMOLED theme, accent colors, animated lyrics backdrop, widget refinements, and RTL/media layout audit.
- **v1.1.0:** Arabic localization (`values-ar`), Arabic lyrics translation, smaller cache caps (`64 / 128 / 256 MB`), and local `.lrc` support.
- **v1.0.0:** Independent BMCHUSIC branding, `com.bmch.bmchusic` package ID, telemetry removal, and signed APK workflow.

## Attribution & License
Based on [BitChord](https://github.com/kushagrasinghx/BitChord) by Kushagra Singh and contributors.
Distributed under the terms of the [GNU General Public License v3.0](LICENSE).
