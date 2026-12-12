package com.music.bitchord.data

import coil3.intercept.Interceptor
import coil3.network.HttpException
import coil3.request.ErrorResult
import coil3.request.ImageResult
import com.music.bitchord.data.model.youTubeThumbnailFallback
import java.util.concurrent.ConcurrentHashMap

/**
 * Falls back to a YouTube video's `hqdefault` when the larger cover
 * [artworkAt][com.music.bitchord.data.model.artworkAt] asked for isn't there.
 *
 * The player, a detail header, the widget and the watch ask for
 * `maxresdefault` or `sddefault`, which only videos uploaded at that
 * resolution have. An old or low-resolution upload answers 404 for both, and
 * without this its cover went blank in exactly the places it is drawn largest,
 * where `hqdefault` had shown before.
 *
 * A URL YouTube answers 404 for is remembered for the process, so the same cover isn't
 * asked for in vain on every recomposition. Every other request passes through
 * untouched.
 */
class YouTubeThumbnailFallback : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val url = request.data as? String ?: return chain.proceed()
        val finalFallback = youTubeThumbnailFallback(url) ?: return chain.proceed()
        val chainUrls = highResChain(url, finalFallback)
        for ((index, candidate) in chainUrls.withIndex()) {
            if (candidate in missing && index < chainUrls.lastIndex) continue
            val result = if (index == 0 && candidate == url) {
                chain.proceed()
            } else {
                chain.withRequest(request.newBuilder().data(candidate).build()).proceed()
            }
            if (result !is ErrorResult) return result
            val is404 = (result.throwable as? HttpException)?.response?.code == 404
            if (is404 && index < chainUrls.lastIndex) {
                missing.add(candidate)
                continue
            }
            if (index == 0 && candidate != finalFallback) {
                return chain.withRequest(request.newBuilder().data(finalFallback).build()).proceed()
            }
            return result
        }
        return chain.withRequest(request.newBuilder().data(finalFallback).build()).proceed()
    }

    internal companion object {
        val missing: MutableSet<String> = ConcurrentHashMap.newKeySet()
        private val THUMB_RENDITION_REGEX = Regex("/(maxresdefault|hq720|sddefault|hqdefault)\\.([a-zA-Z0-9]+)")
        private val RENDITIONS = listOf("maxresdefault", "hq720", "sddefault", "hqdefault")

        fun highResChain(url: String, finalFallback: String): List<String> {
            val match = THUMB_RENDITION_REGEX.find(url) ?: return listOf(url, finalFallback).distinct()
            val startIndex = RENDITIONS.indexOf(match.groupValues[1]).takeIf { it >= 0 } ?: return listOf(url, finalFallback).distinct()
            val ext = match.groupValues[2]
            val prefix = url.substring(0, match.range.first)
            val suffix = url.substring(match.range.last + 1).substringBefore('?')
            return RENDITIONS.drop(startIndex).map { "$prefix/$it.$ext$suffix" }
        }
    }
}
