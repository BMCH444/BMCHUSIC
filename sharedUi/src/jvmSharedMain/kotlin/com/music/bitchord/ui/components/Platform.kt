package com.music.bitchord.ui.components

import coil3.request.ImageRequest

/** Whether what is behind a bar can be blurred as it moves. */
internal expect val canBlur: Boolean

/** Has the picture decoded somewhere its pixels can be read back from. */
internal expect fun ImageRequest.Builder.readable(): ImageRequest.Builder
