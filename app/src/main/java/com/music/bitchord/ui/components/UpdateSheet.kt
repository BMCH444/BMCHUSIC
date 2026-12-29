package com.music.bitchord.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.AppUpdateChecker
import com.music.bitchord.data.AppUpdateChecker.DownloadState
import kotlinx.coroutines.launch

/** A newer version is out: fetch it, watch it arrive, install it. */
@Composable
fun UpdateSheet(update: AppUpdateChecker.UpdateInfo, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val links = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    val state by AppUpdateChecker.download.collectAsStateWithLifecycle()
    AppSheet(onDismiss, title = stringResource(R.string.software_update)) {
        val openPage = closing {
            AppUpdateChecker.resetDownload()
            links.openUri(update.releaseUrl)
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            Text(
                stringResource(
                    when (state) {
                        is DownloadState.Downloading -> R.string.update_downloading_body
                        is DownloadState.Ready -> R.string.update_ready_body
                        is DownloadState.Failed -> R.string.update_failed_body
                        DownloadState.Idle -> R.string.update_available_body
                    },
                    update.version,
                ),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(bottom = 12.dp),
            )
            when (val now = state) {
                is DownloadState.Downloading -> {
                    LinearProgressIndicator({ now.fraction }, Modifier.fillMaxWidth())
                    Quiet(R.string.cancel, AppUpdateChecker::cancelDownload)
                }
                is DownloadState.Ready -> {
                    Main(R.string.install_now) { AppUpdateChecker.installApk(context, now.file) }
                    Quiet(R.string.later, this@AppSheet::close)
                }
                is DownloadState.Failed -> {
                    Text(now.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    Main(R.string.try_again) { scope.launch { AppUpdateChecker.downloadApk(context) } }
                    Quiet(R.string.open_releases_page, openPage)
                }
                DownloadState.Idle -> {
                    Main(R.string.download_now) {
                        if (update.apkUrl != null) scope.launch { AppUpdateChecker.downloadApk(context) } else openPage()
                    }
                    Quiet(R.string.remind_me_later, this@AppSheet::close)
                }
            }
            update.notes?.takeIf { it.isNotBlank() }?.let { notes ->
                Text(
                    stringResource(R.string.whats_new),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                )
                Text(plainNotes(notes), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Main(label: Int, onClick: () -> Unit) =
    Button(onClick, Modifier.fillMaxWidth().padding(top = 4.dp)) { Text(stringResource(label)) }

@Composable
private fun Quiet(label: Int, onClick: () -> Unit) =
    TextButton(onClick, Modifier.fillMaxWidth()) { Text(stringResource(label)) }

/** Release notes as text: headings and bullets kept as lines, Markdown's own marks dropped. */
internal fun plainNotes(markdown: String): String = markdown.trim().lines().joinToString("\n") { line ->
    line.replace(Regex("^#+\\s*"), "")
        .replace(Regex("^(\\s*)[-*]\\s+"), "$1• ")
        .replace(Regex("\\[([^]]+)]\\([^)]*\\)"), "$1")
        .replace("**", "")
        .replace("`", "")
}
