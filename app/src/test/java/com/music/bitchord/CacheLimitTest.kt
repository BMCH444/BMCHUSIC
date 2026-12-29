package com.music.bitchord

import com.music.bitchord.data.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class CacheLimitTest {

    private val mb = 1024L * 1024L

    @Test
    fun `every size on offer is kept as it is`() {
        AppSettings.CACHE_LIMITS_MB.forEach { assertEquals(it * mb, AppSettings.nearestCacheLimit(it * mb)) }
    }

    @Test
    fun `a size an earlier version stored moves up to the next one on offer`() {
        assertEquals(512 * mb, AppSettings.nearestCacheLimit(0L))
        assertEquals(512 * mb, AppSettings.nearestCacheLimit(64 * mb))
        assertEquals(3072 * mb, AppSettings.nearestCacheLimit(2048 * mb))
    }

    @Test
    fun `an unlimited cache becomes the largest one on offer`() {
        assertEquals(10240 * mb, AppSettings.nearestCacheLimit(Long.MAX_VALUE))
    }

    @Test
    fun `the default is one of the sizes on offer`() {
        assertEquals(
            AppSettings.DEFAULT_CACHE_LIMIT_BYTES,
            AppSettings.nearestCacheLimit(AppSettings.DEFAULT_CACHE_LIMIT_BYTES),
        )
    }
}
