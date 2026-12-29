package com.music.bitchord.ui.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.data.model.PLAYER_ART_PX
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.choose_lyrics_provider
import com.music.bitchord.sharedui.resources.decrease_lyrics_offset
import com.music.bitchord.sharedui.resources.export_lyrics_video
import com.music.bitchord.sharedui.resources.increase_lyrics_offset
import com.music.bitchord.sharedui.resources.lyrics_offset
import com.music.bitchord.sharedui.resources.lyrics_offset_description
import com.music.bitchord.sharedui.resources.lyrics_provider_current
import com.music.bitchord.sharedui.resources.lyrics_provider_error
import com.music.bitchord.sharedui.resources.lyrics_provider_fetching
import com.music.bitchord.sharedui.resources.lyrics_provider_found
import com.music.bitchord.sharedui.resources.lyrics_provider_not_fetched
import com.music.bitchord.sharedui.resources.lyrics_provider_not_found
import com.music.bitchord.sharedui.resources.lyrics_provider_use_automatic
import com.music.bitchord.sharedui.resources.romanize_lyrics
import com.music.bitchord.ui.LyricsProviderState
import com.music.bitchord.ui.components.AppSheet
import com.music.bitchord.ui.components.SheetRow
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.icons.AppIcons
import java.util.Locale
import org.jetbrains.compose.resources.stringResource

/** Everything that can be changed about the words: the video, how they sound out, their timing, their source. */
@Composable
internal fun LyricsOptionsSheet(
    state: NowPlaying,
    lyrics: PlayerLyrics,
    extrasUi: LyricExtrasUi,
    positionMs: () -> Long,
    actions: PlayerActions,
    onDismiss: () -> Unit,
) {
    val song = state.song
    val offsets by PlayerSettings.songLyricsOffsets.collectAsStateWithLifecycle()
    val offset = offsets[song.videoId] ?: 0
    val lines = lyrics.lines.orEmpty()
    AppSheet(onDismiss) {
        if (lines.isNotEmpty()) {
            SheetRow(
                stringResource(Res.string.export_lyrics_video),
                icon = AppIcons.Video,
                onClick = {
                    onDismiss()
                    actions.makeLyricsVideo(
                        LyricsVideoExportRequest(
                            song = song,
                            artworkUrl = song.artworkAt(PLAYER_ART_PX),
                            durationMs = state.durationMs,
                            lines = lines,
                            translatedLines = extrasUi.extras.translation,
                            initialPositionMs = positionMs(),
                            lyricsOffsetMs = offset,
                        ),
                    )
                },
            )
            SheetRow(
                stringResource(Res.string.romanize_lyrics),
                icon = AppIcons.Translate,
                onClick = extrasUi.togglePronunciation,
                trailing = {
                    if (extrasUi.extras.loading == LyricExtra.PRONUNCIATION) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    } else {
                        Switch(checked = extrasUi.extras.shown == LyricExtra.PRONUNCIATION, onCheckedChange = null)
                    }
                },
            )
            if (lines.any { it.timeMs > 0 }) OffsetRow(offset) { PlayerSettings.setSongLyricsOffsetMs(song.videoId, it) }
            HorizontalDivider(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
        }
        Text(
            stringResource(Res.string.choose_lyrics_provider),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
        LyricsSource.entries.filterNot { it.hidden }.forEach { source ->
            val found = lyrics.providers[source] ?: LyricsProviderState.NOT_FETCHED
            val current = source == lyrics.source
            SheetRow(
                source.label,
                description = stringResource(
                    when {
                        current -> Res.string.lyrics_provider_current
                        found == LyricsProviderState.FOUND -> Res.string.lyrics_provider_found
                        found == LyricsProviderState.NOT_FOUND -> Res.string.lyrics_provider_not_found
                        found == LyricsProviderState.ERROR -> Res.string.lyrics_provider_error
                        found == LyricsProviderState.FETCHING -> Res.string.lyrics_provider_fetching
                        else -> Res.string.lyrics_provider_not_fetched
                    },
                ),
                enabled = !current && found != LyricsProviderState.NOT_FOUND,
                selected = current,
                onClick = { actions.chooseLyricsProvider(source) },
                trailing = if (found == LyricsProviderState.FETCHING && !current) {
                    { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) }
                } else null,
            )
        }
        if (lyrics.remembered != null) {
            SheetRow(
                stringResource(Res.string.lyrics_provider_use_automatic),
                onClick = {
                    actions.forgetLyricsProvider()
                    onDismiss()
                },
                labelColor = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun OffsetRow(offsetMs: Int, onChange: (Int?) -> Unit) {
    val haptics = rememberHaptics()
    fun step(by: Int) {
        haptics.play(Haptic.Select)
        val next = (offsetMs + by).coerceIn(-MAX_LYRICS_OFFSET_MS, MAX_LYRICS_OFFSET_MS)
        onChange(next.takeIf { it != 0 })
    }
    val sooner = stringResource(Res.string.decrease_lyrics_offset)
    val later = stringResource(Res.string.increase_lyrics_offset)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(Res.string.lyrics_offset), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(Res.string.lyrics_offset_description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FilledTonalIconButton(onClick = { step(-OFFSET_STEP_MS) }, Modifier.semantics { contentDescription = sooner }) { Text("−") }
        Text(
            String.format(Locale.US, "%+.1f", offsetMs / 1000f).takeIf { offsetMs != 0 } ?: "0",
            style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Ltr),
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 52.dp),
        )
        FilledTonalIconButton(onClick = { step(OFFSET_STEP_MS) }, Modifier.semantics { contentDescription = later }) { Text("+") }
    }
}

private const val OFFSET_STEP_MS = 100
