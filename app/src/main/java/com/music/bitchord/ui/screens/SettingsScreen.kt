package com.music.bitchord.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import com.music.bitchord.BuildConfig
import com.music.bitchord.CrashReporter
import com.music.bitchord.R
import com.music.bitchord.data.LocalMediaRepository
import com.music.bitchord.data.lyrics.translationLanguageName
import com.music.bitchord.data.model.Account
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.AudioQuality
import com.music.bitchord.data.settings.ThemeMode
import com.music.bitchord.data.stats.Backup
import com.music.bitchord.playback.AudioCache
import com.music.bitchord.ui.components.SettingsChoice
import com.music.bitchord.ui.components.SettingsGroup
import com.music.bitchord.ui.components.SettingsPageTitle
import com.music.bitchord.ui.components.SettingsRow
import com.music.bitchord.ui.components.SettingsToggle
import com.music.bitchord.ui.components.languageDisplayNameRes
import com.music.bitchord.ui.icons.SfIcons
import java.util.Locale
import kotlinx.coroutines.launch

private const val PROJECT_URL = "https://github.com/BMCH444/BMCHUSIC"

/** Everything there is to set, on one page. */
@Composable
fun SettingsScreen(
    signedIn: Boolean,
    account: Account?,
    /** Which of the account's channels is listening; null for its own profile. */
    channelName: String?,
    onSignIn: () -> Unit,
    onSwitchChannel: () -> Unit,
    onSignOut: () -> Unit,
    onAppLanguage: () -> Unit,
    onTranslationLanguage: () -> Unit,
    onCrashReports: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding),
    ) {
        SettingsPageTitle(stringResource(R.string.settings))
        AccountGroup(signedIn, account, channelName, onSignIn, onSwitchChannel, onSignOut)
        AppearanceGroup(onAppLanguage)
        SoundGroup(signedIn)
        LyricsGroup(onTranslationLanguage)
        StorageGroup()
        BatteryGroup()
        BackupGroup()
        AboutGroup(onCrashReports)
    }
}

@Composable
private fun AccountGroup(
    signedIn: Boolean,
    account: Account?,
    channelName: String?,
    onSignIn: () -> Unit,
    onSwitchChannel: () -> Unit,
    onSignOut: () -> Unit,
) {
    var confirmSignOut by remember { mutableStateOf(false) }
    val name = account?.name ?: stringResource(if (signedIn) R.string.signed_in else R.string.not_signed_in)
    SettingsGroup {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = if (signedIn) onSwitchChannel else onSignIn)
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val picture = account?.thumbnailUrl?.takeIf { signedIn }
            if (picture != null) {
                AsyncImage(
                    model = picture,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(48.dp).clip(CircleShape),
                )
            } else {
                Box(
                    Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.outline),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(SfIcons.Person, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (signedIn) {
                        channelName ?: account?.email?.takeIf { it.isNotBlank() }
                            ?: stringResource(R.string.youtube_music_account)
                    } else {
                        stringResource(R.string.tap_to_sign_in_google)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (signedIn) {
            SettingsRow(
                title = stringResource(R.string.sign_out),
                titleColor = MaterialTheme.colorScheme.error,
                onClick = { confirmSignOut = true },
                trailing = {},
            )
        }
    }
    if (confirmSignOut) {
        ConfirmDialog(
            title = stringResource(R.string.sign_out),
            text = name,
            confirm = stringResource(R.string.sign_out),
            onConfirm = onSignOut,
            onDismiss = { confirmSignOut = false },
        )
    }
}

@Composable
private fun AppearanceGroup(onAppLanguage: () -> Unit) {
    val theme by AppSettings.themeMode.collectAsStateWithLifecycle()
    val language = AppCompatDelegate.getApplicationLocales().get(0)?.toLanguageTag()
        ?: Locale.getDefault().toLanguageTag()
    SettingsGroup {
        SettingsRow(
            title = stringResource(R.string.language),
            icon = SfIcons.Language,
            subtitle = stringResource(languageDisplayNameRes(language)),
            onClick = onAppLanguage,
        )
        SettingsChoice(
            title = stringResource(R.string.appearance),
            icon = SfIcons.Appearance,
            options = listOf(
                stringResource(R.string.system),
                stringResource(R.string.light),
                stringResource(R.string.dark),
            ),
            selectedIndex = ThemeMode.entries.indexOf(theme),
            onSelect = { AppSettings.setThemeMode(ThemeMode.entries[it]) },
        )
    }
}

@Composable
private fun SoundGroup(signedIn: Boolean) {
    val wifi by AppSettings.audioQualityWifi.collectAsStateWithLifecycle()
    val mobile by AppSettings.audioQualityCellular.collectAsStateWithLifecycle()
    val levelled by AppSettings.loudnessNormalization.collectAsStateWithLifecycle()
    val premium by AppSettings.youtubePremiumAudio.collectAsStateWithLifecycle()
    val choices = listOf(stringResource(R.string.low), stringResource(R.string.high))
    fun quality(index: Int) = if (index == 0) AudioQuality.LOW else AudioQuality.HIGH
    SettingsGroup(stringResource(R.string.audio_quality)) {
        SettingsChoice(
            title = stringResource(R.string.on_wifi),
            icon = SfIcons.Wifi,
            options = choices,
            selectedIndex = if (wifi == AudioQuality.LOW) 0 else 1,
            onSelect = { AppSettings.setAudioQualityWifi(quality(it)) },
        )
        SettingsChoice(
            title = stringResource(R.string.on_mobile_data),
            icon = SfIcons.SignalCellularAlt,
            options = choices,
            selectedIndex = if (mobile == AudioQuality.LOW) 0 else 1,
            onSelect = { AppSettings.setAudioQualityCellular(quality(it)) },
        )
        SettingsToggle(
            title = stringResource(R.string.loudness_normalization),
            icon = SfIcons.VolumeUp,
            subtitle = stringResource(R.string.loudness_normalization_subtitle),
            checked = levelled,
            onCheckedChange = AppSettings::setLoudnessNormalization,
        )
        // Only an account with Premium is offered the better stream.
        if (signedIn) {
            SettingsToggle(
                title = stringResource(R.string.youtube_premium_audio),
                icon = SfIcons.AutoAwesome,
                subtitle = stringResource(R.string.youtube_premium_audio_subtitle),
                checked = premium,
                onCheckedChange = AppSettings::setYoutubePremiumAudio,
            )
        }
    }
}

@Composable
private fun LyricsGroup(onTranslationLanguage: () -> Unit) {
    val language by AppSettings.translationLanguage.collectAsStateWithLifecycle()
    SettingsGroup(stringResource(R.string.lyrics)) {
        SettingsRow(
            title = stringResource(R.string.translation_language),
            icon = SfIcons.Translate,
            subtitle = if (language.isBlank()) {
                stringResource(R.string.translation_language_subtitle)
            } else {
                translationLanguageName(
                    language,
                    AppCompatDelegate.getApplicationLocales().get(0) ?: Locale.getDefault(),
                )
            },
            onClick = onTranslationLanguage,
        )
    }
}

@Composable
private fun StorageGroup() {
    val context = LocalContext.current
    val wifiOnly by AppSettings.wifiOnlyDownloads.collectAsStateWithLifecycle()
    val folder by AppSettings.localMusicFolderUri.collectAsStateWithLifecycle()
    val cacheLimit by AppSettings.audioCacheLimitBytes.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { picked ->
        if (picked == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(picked, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        AppSettings.setLocalMusicFolderUri(picked.toString())
    }
    SettingsGroup(stringResource(R.string.storage)) {
        SettingsToggle(
            title = stringResource(R.string.download_wifi_only),
            icon = SfIcons.Download,
            checked = wifiOnly,
            onCheckedChange = AppSettings::setWifiOnlyDownloads,
        )
        SettingsRow(
            title = stringResource(R.string.local_music_folder),
            icon = SfIcons.Folder,
            subtitle = LocalMediaRepository.selectedFolderLabel(folder)
                ?: stringResource(R.string.all_audio_folders),
            onClick = { pickFolder.launch(null) },
        )
        if (folder.isNotBlank()) {
            SettingsRow(
                title = stringResource(R.string.use_all_audio_folders),
                icon = SfIcons.LibraryMusic,
                onClick = { AppSettings.setLocalMusicFolderUri("") },
                trailing = {},
            )
        }
        SettingsChoice(
            title = stringResource(R.string.song_cache_limit),
            icon = SfIcons.Storage,
            options = AppSettings.CACHE_LIMITS_MB.map { if (it < 1024) "$it MB" else "${it / 1024} GB" },
            selectedIndex = AppSettings.CACHE_LIMITS_MB.indexOf((cacheLimit / (1024 * 1024)).toInt()),
            onSelect = { AppSettings.setAudioCacheLimitBytes(AppSettings.CACHE_LIMITS_MB[it] * 1024L * 1024) },
        )
        SettingsRow(
            title = stringResource(R.string.clear_song_cache),
            icon = SfIcons.DeleteSweep,
            onClick = { confirmClear = true },
            trailing = {},
        )
    }
    if (confirmClear) {
        ConfirmDialog(
            title = stringResource(R.string.clear_song_cache_title),
            text = stringResource(R.string.clear_song_cache_warning),
            confirm = stringResource(R.string.clear),
            onConfirm = {
                SingletonImageLoader.get(context).let {
                    it.memoryCache?.clear()
                    it.diskCache?.clear()
                }
                AudioCache.clear { context.toast(R.string.song_cache_cleared) }
            },
            onDismiss = { confirmClear = false },
        )
    }
}

@Composable
private fun BatteryGroup() {
    val eco by AppSettings.ecoMode.collectAsStateWithLifecycle()
    SettingsGroup {
        SettingsToggle(
            title = stringResource(R.string.eco_mode),
            icon = SfIcons.Performance,
            subtitle = stringResource(R.string.eco_mode_subtitle),
            checked = eco,
            onCheckedChange = AppSettings::setEcoMode,
        )
    }
}

/**
 * Both ways go through the system's own file picker, so the file is somewhere
 * the listener can find it and neither needs a storage permission. What
 * happened is shown on the row itself: nobody can check a backup by looking at
 * the app afterwards.
 */
@Composable
private fun BackupGroup() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exported by remember { mutableStateOf<String?>(null) }
    var imported by remember { mutableStateOf<String?>(null) }
    var confirmImport by remember { mutableStateOf(false) }
    val export = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { target ->
        if (target == null) return@rememberLauncherForActivityResult
        scope.launch {
            exported = Backup.exportTo(context, target).fold(
                onSuccess = { context.getString(R.string.export_succeeded, context.countOfMonths(it)) },
                onFailure = { context.failure(R.string.export_failed, it) },
            )
        }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { source: Uri? ->
        if (source == null) return@rememberLauncherForActivityResult
        scope.launch {
            imported = Backup.importFrom(context, source).fold(
                onSuccess = { context.getString(R.string.import_succeeded, context.countOfMonths(it.months), it.from) },
                onFailure = { context.failure(R.string.import_failed, it) },
            )
        }
    }
    SettingsGroup(stringResource(R.string.your_data)) {
        SettingsRow(
            title = stringResource(R.string.export_data),
            icon = SfIcons.FileUpload,
            subtitle = exported ?: stringResource(R.string.export_data_subtitle),
            onClick = { export.launch(Backup.suggestedName()) },
        )
        SettingsRow(
            title = stringResource(R.string.import_data),
            icon = SfIcons.FileDownload,
            subtitle = imported ?: stringResource(R.string.import_data_subtitle),
            onClick = { confirmImport = true },
        )
    }
    // Asked before the picker opens: whichever file is picked, what is on this
    // phone now is replaced by it.
    if (confirmImport) {
        ConfirmDialog(
            title = stringResource(R.string.import_backup_title),
            text = stringResource(R.string.import_backup_warning),
            confirm = stringResource(R.string.choose_file),
            onConfirm = { import.launch(arrayOf("application/json", "text/plain", "*/*")) },
            onDismiss = { confirmImport = false },
        )
    }
}

@Composable
private fun AboutGroup(onCrashReports: () -> Unit) {
    val crashes by CrashReporter.reports.collectAsStateWithLifecycle()
    val links = LocalUriHandler.current
    SettingsGroup {
        SettingsRow(
            title = stringResource(R.string.crash_reports),
            icon = SfIcons.Bug,
            subtitle = crashes.size.takeIf { it > 0 }?.toString(),
            onClick = onCrashReports,
        )
        SettingsRow(
            title = "${stringResource(R.string.app_name)} ${BuildConfig.VERSION_NAME}",
            icon = SfIcons.Info,
            subtitle = "Based on BitChord · GPL-3.0",
            onClick = { runCatching { links.openUri(PROJECT_URL) } },
        )
    }
}

@Composable
private fun ConfirmDialog(
    title: String,
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = { onDismiss(); onConfirm() }) { Text(confirm) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

private fun Context.toast(message: Int) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

private fun Context.failure(message: Int, cause: Throwable): String =
    getString(message, cause.message ?: getString(R.string.unknown_error))

/** "3 months of listening": what a backup is measured in. */
private fun Context.countOfMonths(months: Int): String = if (months == 0) {
    getString(R.string.no_listening_history)
} else {
    resources.getQuantityString(R.plurals.listening_month_count, months, months)
}
