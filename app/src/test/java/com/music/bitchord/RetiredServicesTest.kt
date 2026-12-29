package com.music.bitchord

import com.music.bitchord.auth.RetiredServices
import org.junit.Assert.assertEquals
import org.junit.Test

class RetiredServicesTest {
    @Test
    fun `picks every key of a removed service`() {
        val stored = setOf(
            "discord_token",
            "discord_rpc_enabled",
            "setting.lastfm_session_key",
            "lastfm_username",
            "listenbrainz_enabled",
            "setting.listenbrainz_token",
            "scrobble_min_duration",
            "setting.spotify_spdc_token",
            "signature_api_url",
            "webdav_url",
            "setting.webdav_password",
            "smb_host",
            "automix_performance_mode",
            "equalizer_bands",
            "addon_order",
            "smart_fade_enabled",
            "audio_quality_download",
            "direct_source_stream",
        )
        assertEquals(stored, RetiredServices.keysToErase(stored))
    }

    @Test
    fun `leaves the YouTube session and current settings alone`() {
        val stored = setOf(
            "cookie", "google_account_sessions_v2", "channel_page_id", "theme_mode", "synced_lyrics",
            "audio_quality_wifi", "audio_quality_cellular", "loudness_normalization",
        )
        assertEquals(emptySet<String>(), RetiredServices.keysToErase(stored))
    }
}
