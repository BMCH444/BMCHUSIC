package com.music.bitchord.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import com.music.bitchord.auth.CapturedSession
import com.music.bitchord.auth.WebSessionMode
import com.music.bitchord.auth.YtMusicLoginScreen
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.PageTopBar

/**
 * YouTube Music's own site, over the whole window: to sign in on, or to pick
 * another of the account's channels.
 *
 * @param cookie the session to open the site with, for an account already here.
 * @param onSession hands over what was signed in to, and is told whether it held.
 */
@Composable
fun WebSessionPage(
    mode: WebSessionMode,
    cookie: String?,
    onSession: (CapturedSession, onResult: (Boolean) -> Unit) -> Unit,
    onClose: () -> Unit,
) {
    var captureRequest by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    BackHandler(onBack = onClose)
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column {
            PageTopBar(
                stringResource(if (mode == WebSessionMode.SIGN_IN) R.string.sign_in_youtube_music else R.string.choose_profile),
                onBack = onClose,
            ) {
                if (ready) {
                    TextButton(
                        {
                            failed = false
                            checking = true
                            captureRequest++
                        },
                        enabled = !checking,
                    ) { Text(stringResource(if (checking) R.string.checking else R.string.use_this_profile)) }
                }
            }
            if (ready) {
                Text(
                    stringResource(if (failed) R.string.profile_unavailable else R.string.switch_profile_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = PAGE_GUTTER).padding(bottom = 10.dp),
                )
            }
            YtMusicLoginScreen(
                mode = mode,
                initialCookie = cookie,
                captureRequest = captureRequest,
                onPageReady = { ready = it },
                onCaptureUnavailable = {
                    checking = false
                    failed = true
                },
                onCaptured = { session ->
                    onSession(session) { accepted ->
                        checking = false
                        failed = !accepted
                    }
                },
            )
        }
    }
}
