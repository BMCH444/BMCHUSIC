package com.music.bitchord.data.lyrics

/**
 * The databases [LyricsRepository] can ask, best first. A listener can pick
 * another one for a song from the lyrics page; the pick is stored by name, so
 * this list can be rearranged.
 *
 * The Apple catalogue comes first: it has syllable timing and the second
 * voices. [LRC_RED] holds the documents [BINI_LYRICS] points at, so asking it
 * directly survives the other being down. [LYRICS_PLUS] is as finely timed but
 * runs on volunteer mirrors, so nothing should have to wait for it. The last
 * four only time whole lines, or nothing at all.
 */
enum class LyricsSource(val label: String) {
    LRC_RED("lrc.red"),
    BINI_LYRICS("BiniLyrics"),
    BETTER_LYRICS("BetterLyrics"),
    BETTER_LYRICS_PORTATO("BetterLyrics Portato"),
    LYRICS_PLUS("LyricsPlus"),
    UNISON("Unison"),
    YOUTUBE_TRANSCRIPT("YouTube captions"),
    YOUTUBE_MUSIC("YouTube Music"),
    KUGOU("KuGou"),
    LRCLIB("LRCLIB"),
    GENIUS("Genius"),
}
