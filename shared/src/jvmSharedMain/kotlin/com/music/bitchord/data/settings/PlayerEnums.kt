package com.music.bitchord.data.settings

/** How much of YouTube's audio ladder a connection may use: [maxKbps] is the ceiling. */
enum class AudioQuality(val maxKbps: Int) {
    /** The smallest stream there is, about 30 MB an hour. */
    LOW(64),

    /** The best one, whatever its bitrate; about 70 MB an hour. */
    HIGH(Int.MAX_VALUE),
}

