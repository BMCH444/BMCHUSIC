package com.music.bitchord.auth

import android.content.Context
import android.content.SharedPreferences
import android.webkit.CookieManager
import androidx.work.WorkManager
import java.io.File
import java.security.KeyStore

/**
 * Forgets what earlier versions stored for services and features this app no longer has.
 *
 * An update keeps the app's files, so a token for a removed service would sit
 * on the phone forever with nothing left to use it and no screen to delete it.
 */
object RetiredServices {

    /** Raised whenever a service is added below, so an updated app looks once more. */
    private const val VERSION = 1
    private const val KEY_VERSION = "retired_services_version"

    private val PREFIXES = listOf(
        "discord_", "lastfm_", "listenbrainz_", "scrobble_", "spotify_", "signature_api_", "webdav_", "smb_",
        "automix_", "equalizer_", "addon_",
    )
    private val KEYS = setOf(
        "audio_quality_download",
        "bit_perfect_mode",
        "convert_for_limited_dac",
        "crossfade_seconds",
        "direct_source_stream",
        "dolby_atmos",
        "loudness_off_on_speaker",
        "output_pcm_mode",
        "playback_pitch",
        "playback_speed",
        "prefer_music_only",
        "prefer_usb_dac",
        "reverb_amount",
        "smart_fade_enabled",
        "smart_version_alignment",
        "spatial_audio",
        "upgrade_length_slack_seconds",
        "usb_allow_fixed_volume",
    )
    private val PREF_FILES = listOf(
        "bitchord_scrobble_outbox",
        "bitchord_drive_backup",
        "bitchord_listen_together",
        "bitchord_party_secret",
        "bitchord_party_secret_plain",
        "bitchord_party_queue_stash",
        "bitchord_playlist_sync",
        "bitchord_sources",
        "bitchord_sources_plain",
        "bitchord_addon_auth",
        "bitchord_addon_auth_secure",
        "bitchord_tester",
        "bitchord_tester_secure",
        "bitchord_original_versions",
    )
    private val CACHE_FOLDERS = listOf("canvas", "remote_art")
    private val DATA_FOLDERS = listOf(
        "listening-peers",
        "listening-synced",
        "artist_facts.json",
        "replay_heatmaps.json",
        "smart_analysis",
        "beat_this_int8.onnx",
        "beat_this_final0_q8.onnx",
        "beat_this_final0_q8.onnx.part",
        "vocals_umxhq_int8.onnx",
        "vocals_umxhq_int8.onnx.part",
    )
    private val BACKGROUND_WORK = listOf(
        "drive_sync",
        "drive_sync_catch_up",
        "playlist_sync",
        "playlist_sync_now",
        "liked_sync_soon",
    )
    private const val ADDON_KEY_PREFIX = "bitchord_addon_auth_"
    private val WEB_ORIGINS = listOf(
        "https://discord.com",
        "https://discordapp.com",
        "https://open.spotify.com",
        "https://accounts.spotify.com",
    )

    /** The keys in [stored] that belong to a removed service, with or without [AuthStore]'s own prefix. */
    internal fun keysToErase(stored: Set<String>): Set<String> = stored.filterTo(mutableSetOf()) { key ->
        val name = key.removePrefix(AuthStore.SETTING_PREFIX)
        name in KEYS || PREFIXES.any(name::startsWith)
    }

    /** Runs once per [VERSION]. Safe to repeat: a key already gone is simply not found. */
    fun erase(context: Context, settings: SharedPreferences, credentials: SharedPreferences) {
        if (settings.getInt(KEY_VERSION, 0) >= VERSION) return
        var used = false
        for (prefs in listOf(settings, credentials)) {
            val keys = keysToErase(prefs.all.keys)
            if (keys.isEmpty()) continue
            used = true
            prefs.edit().apply { keys.forEach(::remove) }.apply()
        }
        PREF_FILES.forEach(context::deleteSharedPreferences)
        CACHE_FOLDERS.forEach { File(context.cacheDir, it).deleteRecursively() }
        DATA_FOLDERS.forEach { File(context.filesDir, it).deleteRecursively() }
        // A job queued by an earlier version names a class that is gone.
        runCatching {
            val work = WorkManager.getInstance(context)
            BACKGROUND_WORK.forEach(work::cancelUniqueWork)
        }
        // The addon sign-in kept its key in the phone's own key store.
        runCatching {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            store.aliases().toList().filter { it.startsWith(ADDON_KEY_PREFIX) }.forEach(store::deleteEntry)
        }
        // Loading a WebView is slow and some devices have none, so only a phone
        // that used one of these services pays for clearing its cookies.
        if (used) runCatching {
            val manager = CookieManager.getInstance()
            WEB_ORIGINS.forEach { origin -> expireCookies(manager, origin) }
            manager.flush()
        }
        settings.edit().putInt(KEY_VERSION, VERSION).apply()
    }

    private fun expireCookies(manager: CookieManager, origin: String) {
        val host = origin.substringAfter("://").split('.').takeLast(2).joinToString(".")
        manager.getCookie(origin).orEmpty().split(';').forEach { entry ->
            val name = entry.substringBefore('=').trim()
            if (name.isEmpty()) return@forEach
            val expired = "$name=; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Max-Age=0; Path=/"
            manager.setCookie(origin, expired)
            manager.setCookie(origin, "$expired; Domain=.$host")
        }
    }
}
