<div align="center">

<img src="Logo.png" alt="BMCHUSIC official app icon" width="180" />

# BMCHUSIC

### Custom Audio-Only Android YouTube Music Client

[![License](https://img.shields.io/github/license/BMCH444/BMCHUSIC?style=for-the-badge&labelColor=0d1117)](LICENSE)

</div>

> **BMCHUSIC** is a custom, phone-focused audio-only Android music client forked from [BitChord](https://github.com/kushagrasinghx/BitChord) and licensed under the **GNU General Public License v3.0** (`GPL-3.0`).

---

## Key Features (`v1.3.0`)
- **Official BMCHUSIC Visual Identity:** Custom red/pink/white/black Play + M monogram launcher icons, adaptive icon layers, splash screen branding, and in-app marks.
- **Strict Audio-Only Playback:** Disables YouTube music-video stream decoding and surfaces while showcasing full-screen album artwork with smooth bottom fade blending, dynamic mesh colors, animated cover canvases, and progressive YouTube thumbnail fallback (`maxresdefault -> hq720 -> sddefault -> hqdefault`).
- **BMCH Lyrics Video Export:** Render up to 30-second vertical `9:16` MP4 clips (`720p` / `1080p`, `30` / device-supported `60 FPS`) locally via Media3 `Transformer` with live WYSIWYG preview, word-by-word animation, animated cover mesh backdrop, optional Arabic translation (`Vazirmatn`), optional BMCHUSIC watermark, and synchronized song audio.
- **Lyrics Provider Management:** Dedicated **Settings → Lyrics → Lyrics Providers** screen supporting `lrc.red`, `BiniLyrics`, `BetterLyrics`, `BetterLyrics Portato`, `LyricsPlus`, `Unison`, `YouTube captions`, `YouTube Music`, `KuGou`, `LRCLIB`, and `Genius`, with global preferred pinning, priority reordering, automatic error fallback, per-song saved provider memory, and full Arabic/English localization.
- **Arabic RTL & Theme Polish:** Full Arabic (`values-ar`) localization with RTL-safe forced-LTR media scrubbers/timelines, AMOLED Pure Black theme, curated accent palettes, Equalizer presets, Automix/crossfade, local `.lrc` lyrics, and single-file Backup & Restore.

## Release Milestones
- **v1.3.0 (`versionCode = 5`):** Official BMCHUSIC logo, BMCH Lyrics Video Export (`9:16` MP4 + Arabic translation), strict audio-only playback & mandatory full-screen artwork, Lyrics Provider Management, regression test suite, and multi-locale parity.
- **v1.2.1 (`versionCode = 4`):** Full-screen stability baseline and CI-verified signed release.
- **v1.2.0 (`versionCode = 3`):** AMOLED theme, accent colors, animated lyrics backdrop, widget refinements, and RTL/media layout audit.
- **v1.1.0:** Arabic localization (`values-ar`), Arabic lyrics translation, smaller cache caps (`64 / 128 / 256 MB`), and local `.lrc` support.
- **v1.0.0:** Independent BMCHUSIC branding, `com.bmch.bmchusic` package ID, telemetry removal, and signed APK workflow.

## Attribution & License
Based on [BitChord](https://github.com/kushagrasinghx/BitChord) by Kushagra Singh and contributors.
Distributed under the terms of the [GNU General Public License v3.0](LICENSE).
