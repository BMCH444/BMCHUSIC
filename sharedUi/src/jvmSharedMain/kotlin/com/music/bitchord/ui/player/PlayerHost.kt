package com.music.bitchord.ui.player

import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.flow.StateFlow

/** What the player needs from the app around it. Installed once, before the player is first drawn. */
interface PlayerHost {
    val settings: PlayerSettingsSource

    suspend fun translateLyrics(trackId: String, lines: List<LyricLine>, targetLanguageTag: String): LyricsTranslationResult

    suspend fun romanizeLyrics(trackId: String, lines: List<LyricLine>, targetLanguageTag: String): LyricsRomanizationResult

    /** A short, non-blocking notice. */
    fun showMessage(message: String)
}

/** The settings the player reads, named and typed as AppSettings has them. */
interface PlayerSettingsSource {
    val reduceAnimation: StateFlow<Boolean>

    /** A language code, or blank to follow the app's own. */
    val translationLanguage: StateFlow<String>

    /** How far each song's lyrics are shifted against the sound, by video id. */
    val songLyricsOffsets: StateFlow<Map<String, Int>>

    fun setSongLyricsOffsetMs(songId: String, offsetMs: Int?)
}

object PlayerPlatform {
    @Volatile
    private var installed: PlayerHost? = null

    val host: PlayerHost
        get() = installed ?: error("PlayerPlatform.install() was never called")

    fun install(host: PlayerHost) {
        installed = host
    }
}

internal val PlayerSettings: PlayerSettingsSource
    get() = PlayerPlatform.host.settings

/** How far lyrics can be shifted, in milliseconds either way. */
const val MAX_LYRICS_OFFSET_MS = 5_000

sealed interface LyricsTranslationResult {
    data class Translated(val lines: List<LyricLine>) : LyricsTranslationResult
    data class SameLanguage(val language: String) : LyricsTranslationResult
    data object Unavailable : LyricsTranslationResult
}

sealed interface LyricsRomanizationResult {
    data class Romanized(val lines: List<LyricLine>) : LyricsRomanizationResult
    data object AlreadyRomanized : LyricsRomanizationResult
    data object Unavailable : LyricsRomanizationResult
}

/** A song and its words, handed over to be made into a short vertical or square clip. */
data class LyricsVideoExportRequest(
    val song: Song,
    val artworkUrl: String?,
    val durationMs: Long,
    val lines: List<LyricLine>,
    val translatedLines: List<LyricLine>? = null,
    val initialPositionMs: Long = 0L,
    val lyricsOffsetMs: Int = 0,
)

/** Media3's repeat modes, by value, so the player can speak them without Media3. */
object RepeatModes {
    const val OFF = 0
    const val ONE = 1
    const val ALL = 2
}
