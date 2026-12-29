package com.music.bitchord

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.drawable.toDrawable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.ThemeMode
import com.music.bitchord.playback.MusicLink
import com.music.bitchord.playback.PlayerDeepLink
import com.music.bitchord.ui.RivoApp
import com.music.bitchord.ui.theme.RivoTheme

/** The app's one screen: everything it shows is drawn by [RivoApp]. */
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consume(intent)
        setContent {
            val mode by AppSettings.themeMode.collectAsStateWithLifecycle()
            val dark = when (mode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            RivoTheme(dark) {
                // Takes over from the splash picture, which would show wherever the page is late to draw.
                val background = MaterialTheme.colorScheme.background
                LaunchedEffect(background) { window.setBackgroundDrawable(background.toArgb().toDrawable()) }
                RivoApp(dark)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consume(intent)
    }

    /** Takes a notification tap, a link, a shared text or an audio file out of [intent] for the app to act on. */
    private fun consume(intent: Intent) {
        PlayerDeepLink.consume(intent)
        MusicLink.consume(intent)
    }
}
