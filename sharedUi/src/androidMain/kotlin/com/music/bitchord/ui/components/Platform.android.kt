package com.music.bitchord.ui.components

import android.os.Build
import coil3.request.ImageRequest
import coil3.request.allowHardware

internal actual val canBlur: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

internal actual fun ImageRequest.Builder.readable(): ImageRequest.Builder = allowHardware(false)
