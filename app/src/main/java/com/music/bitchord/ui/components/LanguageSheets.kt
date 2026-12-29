package com.music.bitchord.ui.components

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.LocaleTags
import com.music.bitchord.data.lyrics.TRANSLATION_LANGUAGES
import com.music.bitchord.data.lyrics.translationLanguageName
import com.music.bitchord.data.settings.AppSettings
import java.util.Locale

data class AppLanguage(val tag: String, val nameRes: Int)

/** Every language the app has strings in. */
val SUPPORTED_LANGUAGES = listOf(
    AppLanguage("en", R.string.english),
    AppLanguage("ar", R.string.arabic),
    AppLanguage("es", R.string.spanish),
    AppLanguage("fr", R.string.french),
    AppLanguage("de", R.string.german),
    AppLanguage("pl", R.string.polish),
    AppLanguage("pt", R.string.portuguese),
    AppLanguage("id", R.string.indonesian),
    AppLanguage("hi", R.string.hindi),
    AppLanguage("ja", R.string.japanese),
    AppLanguage("ru", R.string.russian),
    AppLanguage("zh-CN", R.string.chinese_simplified),
    AppLanguage("zh-TW", R.string.chinese_traditional),
    AppLanguage("he", R.string.hebrew),
    AppLanguage("it", R.string.italian),
    AppLanguage("tr", R.string.turkish),
    AppLanguage("th", R.string.thai),
    AppLanguage("vi", R.string.vietnamese),
    AppLanguage("ko", R.string.korean),
)

/** The name of the app language closest to [languageTag]. */
fun languageDisplayNameRes(languageTag: String): Int {
    val wanted = LocaleTags.normalizeAppTag(languageTag)
    return SUPPORTED_LANGUAGES.firstOrNull { LocaleTags.normalizeAppTag(it.tag) == wanted }?.nameRes ?: R.string.english
}

/** The language the app is showing: the one picked here, or the phone's. */
fun appLocale(): Locale = AppCompatDelegate.getApplicationLocales().get(0) ?: Locale.getDefault()

@Composable
fun AppLanguageSheet(onDismiss: () -> Unit) {
    val current = LocaleTags.normalizeAppTag(appLocale().toLanguageTag())
    AppSheet(onDismiss, title = stringResource(R.string.app_language), scrolls = false) {
        LazyColumn {
            items(SUPPORTED_LANGUAGES, key = { it.tag }) { language ->
                SheetRow(
                    stringResource(language.nameRes),
                    closing { AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language.tag)) },
                    selected = LocaleTags.normalizeAppTag(language.tag) == current,
                )
            }
        }
    }
}

/** What lyrics are translated into: the app's own language unless another is picked. */
@Composable
fun TranslationLanguageSheet(onDismiss: () -> Unit) {
    val chosen by AppSettings.translationLanguage.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    val locale = appLocale()
    val named = remember(locale) { TRANSLATION_LANGUAGES.map { it to translationLanguageName(it.code, locale) } }
    val shown = remember(named, query) {
        val needle = query.trim()
        named.filter { (language, name) ->
            name.contains(needle, ignoreCase = true) || language.fallbackName.contains(needle, ignoreCase = true)
        }
    }
    AppSheet(onDismiss, title = stringResource(R.string.translation_language), scrolls = false) {
        SearchField(query, { query = it }, stringResource(R.string.search_languages), Modifier.padding(horizontal = 24.dp, vertical = 6.dp))
        // As tall as it can be from the start: a sheet that shrank with every
        // letter typed would slide out from under the finger.
        LazyColumn(Modifier.fillMaxHeight()) {
            if (query.isBlank()) {
                item {
                    SheetRow(
                        stringResource(R.string.translation_language_app_default),
                        closing { AppSettings.setTranslationLanguage("") },
                        selected = chosen.isBlank(),
                    )
                }
            }
            items(shown, key = { it.first.code }) { (language, name) ->
                SheetRow(
                    name,
                    closing { AppSettings.setTranslationLanguage(language.code) },
                    description = language.fallbackName.takeIf { !it.equals(name, ignoreCase = true) },
                    selected = chosen.equals(language.code, ignoreCase = true),
                )
            }
            if (shown.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.no_languages_match),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                    )
                }
            }
        }
    }
}
