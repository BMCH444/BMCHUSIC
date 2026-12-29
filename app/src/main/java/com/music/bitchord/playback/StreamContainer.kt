package com.music.bitchord.playback

import android.net.Uri
import java.io.IOException

/**
 * A track whose stream is an HLS playlist rather than audio: a live broadcast.
 *
 * The item is built before its stream is known, so it is first opened as an
 * ordinary file. [LiveStreamException] says it is not one, and
 * [PlaybackService] plays the item again under [markedForHls].
 */
internal object StreamContainer {

    private const val REOPEN_PARAMETER = "hls"

    /** Whether [url] is a playlist of the audio rather than the audio. */
    fun isPlaylist(url: String): Boolean =
        url.substringBefore('?').endsWith(".m3u8", ignoreCase = true) || "/hls_playlist/" in url

    /**
     * [uri] with a marker that makes it a different address, so Media3 builds
     * an HLS source for it instead of keeping the one that failed.
     */
    fun markedForHls(uri: String): String =
        if ("$REOPEN_PARAMETER=1" in uri) uri else "$uri${if ('?' in uri) '&' else '?'}$REOPEN_PARAMETER=1"

    fun isReopened(uri: Uri): Boolean =
        uri.isHierarchical && uri.getQueryParameter(REOPEN_PARAMETER) == "1"
}

/** The track is a live broadcast, and has to be opened as HLS. */
internal class LiveStreamException : IOException("live broadcast, served as an HLS playlist")
