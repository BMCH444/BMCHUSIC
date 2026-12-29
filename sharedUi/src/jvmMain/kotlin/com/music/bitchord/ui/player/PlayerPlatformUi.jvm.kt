package com.music.bitchord.ui.player

import androidx.compose.runtime.Composable
import java.util.Locale

@Composable
internal actual fun KeepScreenOn(enabled: Boolean) = Unit

@Composable
internal actual fun appLanguageTag(): String = Locale.getDefault().toLanguageTag()

@Composable
internal actual fun PlayerBackHandler(enabled: Boolean, onBack: () -> Unit) = Unit
