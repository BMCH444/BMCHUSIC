package com.music.bitchord.ui.player

import androidx.compose.runtime.Composable

/** Holds the screen on while the lyrics are being read along with. */
@Composable
internal expect fun KeepScreenOn(enabled: Boolean)

/** The app's language, as a BCP 47 tag. */
@Composable
internal expect fun appLanguageTag(): String

/** Back, for the player while it is up. A later call is the one back reaches first. */
@Composable
internal expect fun PlayerBackHandler(enabled: Boolean, onBack: () -> Unit)
