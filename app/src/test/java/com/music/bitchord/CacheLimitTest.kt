package com.music.bitchord

import com.music.bitchord.data.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class CacheLimitTest {

    @Test
    fun `cache limits allow 64 128 and 256 MB and clamp below minimum`() {
        val mb = 1024L * 1024L
        assertEquals(64L * mb, AppSettings.clampCacheLimit(64L * mb))
        assertEquals(128L * mb, AppSettings.clampCacheLimit(128L * mb))
        assertEquals(256L * mb, AppSettings.clampCacheLimit(256L * mb))
        assertEquals(512L * mb, AppSettings.clampCacheLimit(512L * mb))
        assertEquals(AppSettings.MAX_CACHE_LIMIT_BYTES, AppSettings.clampCacheLimit(AppSettings.MAX_CACHE_LIMIT_BYTES))
        assertEquals(AppSettings.MIN_CACHE_LIMIT_BYTES, AppSettings.clampCacheLimit(0L))
        assertEquals(AppSettings.MIN_CACHE_LIMIT_BYTES, AppSettings.clampCacheLimit(16L * mb))
        assertEquals(
            AppSettings.UNLIMITED_CACHE_LIMIT_BYTES,
            AppSettings.clampCacheLimit(AppSettings.MAX_CACHE_LIMIT_BYTES + 1L),
        )
    }
}
