package com.music.bitchord.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.LocaleTags
import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.translationLanguageName
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.lyrics_already_in_language
import com.music.bitchord.sharedui.resources.lyrics_already_romanized
import com.music.bitchord.sharedui.resources.lyrics_romanization_unavailable
import com.music.bitchord.sharedui.resources.lyrics_translation_unavailable
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** What can be written small beneath each line of the lyrics. */
internal enum class LyricExtra { TRANSLATION, PRONUNCIATION }

/**
 * The second line under every lyric: asked for, fetched once per song and
 * language, and shown or hidden from then on without another request.
 */
@Stable
internal class LyricExtras(private val scope: CoroutineScope) {
    private val fetched = mutableMapOf<LyricExtra, List<LyricLine>>()
    private var job: Job? = null

    var shown by mutableStateOf<LyricExtra?>(null)
        private set
    var loading by mutableStateOf<LyricExtra?>(null)
        private set

    val lines: List<LyricLine>? get() = shown?.let(fetched::get)
    val translation: List<LyricLine>? get() = fetched[LyricExtra.TRANSLATION]

    /** [fetch] answers with the lines, or null once it has told the user why there are none. */
    fun toggle(extra: LyricExtra, fetch: suspend () -> List<LyricLine>?) {
        if (loading == extra) return
        job?.cancel()
        loading = null
        when {
            shown == extra -> shown = null
            extra in fetched -> shown = extra
            else -> {
                loading = extra
                job = scope.launch {
                    val lines = fetch()
                    if (lines != null) {
                        fetched[extra] = lines
                        shown = extra
                    }
                    loading = null
                }
            }
        }
    }

    fun cancel() {
        job?.cancel()
    }
}

/** The language lyrics are translated into: the one chosen in Settings, or the app's own. */
@Composable
internal fun rememberTranslationLanguage(): String {
    val appLanguage = appLanguageTag()
    val chosen by PlayerSettings.translationLanguage.collectAsStateWithLifecycle()
    // A code chosen in Settings is already what the endpoint wants. An app tag is cut
    // to its base language, except Chinese: bare "zh" comes back Simplified.
    return remember(appLanguage, chosen) {
        chosen.ifBlank {
            if (LocaleTags.isChineseTag(appLanguage)) {
                LocaleTags.translationWireTarget(appLanguage)
            } else {
                Locale.forLanguageTag(appLanguage).language.ifBlank { "en" }
            }
        }
    }
}

internal class LyricExtrasUi(
    val extras: LyricExtras,
    val toggleTranslation: () -> Unit,
    val togglePronunciation: () -> Unit,
)

@Composable
internal fun rememberLyricExtras(trackId: String, lyrics: List<LyricLine>?): LyricExtrasUi {
    val language = rememberTranslationLanguage()
    val appLanguage = appLanguageTag()
    val scope = rememberCoroutineScope()
    val extras = remember(trackId, language, lyrics) { LyricExtras(scope) }
    DisposableEffect(extras) { onDispose { extras.cancel() } }
    val languageName = remember(appLanguage, language) { translationLanguageName(language, Locale.forLanguageTag(appLanguage)) }
    val sameLanguage = stringResource(Res.string.lyrics_already_in_language, languageName)
    val noTranslation = stringResource(Res.string.lyrics_translation_unavailable)
    val alreadyLatin = stringResource(Res.string.lyrics_already_romanized)
    val noPronunciation = stringResource(Res.string.lyrics_romanization_unavailable)
    val host = PlayerPlatform.host
    return LyricExtrasUi(
        extras = extras,
        toggleTranslation = {
            val lines = lyrics.orEmpty()
            if (lines.isNotEmpty()) {
                extras.toggle(LyricExtra.TRANSLATION) {
                    when (val result = host.translateLyrics(trackId, lines, language)) {
                        is LyricsTranslationResult.Translated -> result.lines
                        is LyricsTranslationResult.SameLanguage -> null.also { host.showMessage(sameLanguage) }
                        LyricsTranslationResult.Unavailable -> null.also { host.showMessage(noTranslation) }
                    }
                }
            }
        },
        togglePronunciation = {
            val lines = lyrics.orEmpty()
            if (lines.isNotEmpty()) {
                extras.toggle(LyricExtra.PRONUNCIATION) {
                    when (val result = host.romanizeLyrics(trackId, lines, language)) {
                        is LyricsRomanizationResult.Romanized -> result.lines
                        LyricsRomanizationResult.AlreadyRomanized -> null.also { host.showMessage(alreadyLatin) }
                        LyricsRomanizationResult.Unavailable -> null.also { host.showMessage(noPronunciation) }
                    }
                }
            }
        },
    )
}
