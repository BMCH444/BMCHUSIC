package com.music.bitchord.ui.player

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.LyricsTranslation
import com.music.bitchord.data.settings.AppSettings

/** The app's side of the player: its settings, the translator and the phone's own notices. */
class AndroidPlayerHost(context: Context) : PlayerHost {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())

    override val settings = object : PlayerSettingsSource {
        override val reduceAnimation get() = AppSettings.effectiveEcoMode
        override val translationLanguage get() = AppSettings.translationLanguage
        override val songLyricsOffsets get() = AppSettings.songLyricsOffsets

        override fun setSongLyricsOffsetMs(songId: String, offsetMs: Int?) = AppSettings.setSongLyricsOffsetMs(songId, offsetMs)
    }

    override suspend fun translateLyrics(trackId: String, lines: List<LyricLine>, targetLanguageTag: String): LyricsTranslationResult =
        when (val result = LyricsTranslation.translate(trackId, lines, targetLanguageTag)) {
            is LyricsTranslation.Result.Translated -> LyricsTranslationResult.Translated(result.lines)
            is LyricsTranslation.Result.SameLanguage -> LyricsTranslationResult.SameLanguage(result.language)
            LyricsTranslation.Result.Unavailable -> LyricsTranslationResult.Unavailable
        }

    override suspend fun romanizeLyrics(trackId: String, lines: List<LyricLine>, targetLanguageTag: String): LyricsRomanizationResult =
        when (val result = LyricsTranslation.romanize(trackId, lines, targetLanguageTag)) {
            is LyricsTranslation.RomanizationResult.Romanized -> LyricsRomanizationResult.Romanized(result.lines)
            LyricsTranslation.RomanizationResult.AlreadyRomanized -> LyricsRomanizationResult.AlreadyRomanized
            LyricsTranslation.RomanizationResult.Unavailable -> LyricsRomanizationResult.Unavailable
        }

    override fun showMessage(message: String) {
        main.post { Toast.makeText(app, message, Toast.LENGTH_SHORT).show() }
    }
}
