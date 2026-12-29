package com.music.bitchord.ui.components

import coil3.request.ImageRequest

internal actual val canBlur: Boolean = true

internal actual fun ImageRequest.Builder.readable(): ImageRequest.Builder = this
