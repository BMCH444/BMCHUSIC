package com.music.bitchord.data.settings

/** How much of YouTube's audio ladder a connection may use: [maxKbps] is the ceiling. */
enum class AudioQuality(val maxKbps: Int) {
    /** The smallest stream there is, about 30 MB an hour. */
    LOW(64),

    /** The best one, whatever its bitrate; about 70 MB an hour. */
    HIGH(Int.MAX_VALUE),
}

/** What the phone's main player stands on, below the artwork. */
enum class PlayerTheme {
    /** The artwork's own colours hung off its bottom edge, as a mesh. */
    DEFAULT,

    /** v1.5's four quantised blobs, drifting behind the whole screen. */
    LEGACY,

    /** The cover blurred across the whole screen, as the lyrics and queue are. */
    SIMPLE,
}

/** The surface that was last open inside the expanded player. */
enum class LastPlayerScreen {
    MAIN,
    LYRICS,
    QUEUE,
}

/** Font scaling presets for the expanded player lyrics view. */
enum class LyricsFontSize(val scale: Float) {
    SMALL(0.85f),
    DEFAULT(1.0f),
    LARGE(1.18f),
    EXTRA_LARGE(1.36f),
}

/** Horizontal alignment preference for player lyrics lines. */
enum class LyricsTextAlignment {
    AUTO,
    CENTER,
}

