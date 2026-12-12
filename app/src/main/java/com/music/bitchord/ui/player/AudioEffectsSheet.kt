package com.music.bitchord.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.AudioEffectPreset
import com.music.bitchord.playback.AbLoop
import com.music.bitchord.playback.audio.bitperfect.BitPerfectOutput
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.icons.SfIcons
import dev.chrisbanes.haze.HazeState
import java.util.Locale
import kotlin.math.roundToInt

private val EFFECTS_CARD_SHAPE = RoundedCornerShape(16.dp)

/**
 * Sound Effects studio drawer: quick presets (Slowed+Reverb, Nightcore, Concert Hall),
 * live speed & pitch sliders, stereo Freeverb amount, and A–B section loop controls.
 */
@Composable
internal fun AudioEffectsSheet(
    hazeState: HazeState,
    songTitle: String,
    songArtist: String,
    positionMs: Long,
    durationMs: Long,
    trackId: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val speed by AppSettings.playbackSpeed.collectAsStateWithLifecycle()
    val pitch by AppSettings.playbackPitch.collectAsStateWithLifecycle()
    val reverb by AppSettings.reverbAmount.collectAsStateWithLifecycle()
    val activePreset by AppSettings.audioEffectPreset.collectAsStateWithLifecycle()
    val abLoop by AbLoop.state.collectAsStateWithLifecycle()
    val bitPerfect by BitPerfectOutput.status.collectAsStateWithLifecycle()

    PlayerDrawer(
        hazeState = hazeState,
        title = stringResource(R.string.audio_effects),
        onDismiss = onDismiss,
        modifier = modifier,
        titleGap = 6.dp,
        maxHeight = (LocalConfiguration.current.screenHeightDp * 0.88f).dp,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (songTitle.isNotBlank()) {
                Text(
                    text = if (songArtist.isNotBlank()) "$songTitle · $songArtist" else songTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.65f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            // Quick Presets row.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(EFFECTS_CARD_SHAPE)
                    .background(Color.White.copy(alpha = 0.06f))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = stringResource(R.string.audio_effect_preset),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.78f),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AudioEffectPreset.entries.forEach { preset ->
                        val selected = activePreset == preset
                        val label = when (preset) {
                            AudioEffectPreset.NORMAL -> stringResource(R.string.preset_normal)
                            AudioEffectPreset.SLOWED_REVERB -> stringResource(R.string.preset_slowed_reverb)
                            AudioEffectPreset.NIGHTCORE -> stringResource(R.string.preset_nightcore)
                            AudioEffectPreset.CONCERT_HALL -> stringResource(R.string.preset_concert_hall)
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (selected) Color.White.copy(alpha = 0.24f)
                                    else Color.White.copy(alpha = 0.08f),
                                )
                                .border(
                                    width = if (selected) 1.dp else 0.5.dp,
                                    color = if (selected) Color.White.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.14f),
                                    shape = CircleShape,
                                )
                                .clickable {
                                    haptics.play(Haptic.Select)
                                    AppSettings.applyAudioEffectPreset(preset)
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                ),
                                color = Color.White,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            // Speed, Pitch & Reverb sliders.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(EFFECTS_CARD_SHAPE)
                    .background(Color.White.copy(alpha = 0.06f))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                EffectSliderHeader(
                    label = stringResource(R.string.playback_speed_label),
                    valueText = String.format(Locale.US, "%.2fx", speed),
                    canReset = kotlin.math.abs(speed - 1f) > 0.01f,
                    onReset = {
                        haptics.play(Haptic.Tap)
                        AppSettings.setPlaybackSpeed(1.0f)
                    },
                )
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Slider(
                        value = speed,
                        onValueChange = { raw ->
                            val snapped = ((raw * 20f).roundToInt() / 20f).coerceIn(0.5f, 2.0f)
                            AppSettings.setPlaybackSpeed(snapped)
                        },
                        valueRange = 0.5f..2.0f,
                        colors = effectSliderColors(),
                    )
                }

                EffectSliderHeader(
                    label = stringResource(R.string.playback_pitch_label),
                    valueText = String.format(Locale.US, "%.2fx", pitch),
                    canReset = kotlin.math.abs(pitch - 1f) > 0.01f,
                    onReset = {
                        haptics.play(Haptic.Tap)
                        AppSettings.setPlaybackPitch(1.0f)
                    },
                )
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Slider(
                        value = pitch,
                        onValueChange = { raw ->
                            val snapped = ((raw * 20f).roundToInt() / 20f).coerceIn(0.5f, 2.0f)
                            AppSettings.setPlaybackPitch(snapped)
                        },
                        valueRange = 0.5f..2.0f,
                        colors = effectSliderColors(),
                    )
                }

                EffectSliderHeader(
                    label = stringResource(R.string.reverb_amount_label),
                    valueText = "${(reverb * 100f).roundToInt()}%",
                    canReset = reverb > 0.01f,
                    onReset = {
                        haptics.play(Haptic.Tap)
                        AppSettings.setReverbAmount(0f)
                    },
                )
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Slider(
                        value = reverb,
                        onValueChange = { raw ->
                            val snapped = ((raw * 50f).roundToInt() / 50f).coerceIn(0f, 1f)
                            AppSettings.setReverbAmount(snapped)
                        },
                        valueRange = 0f..1f,
                        colors = effectSliderColors(),
                    )
                }

                if (bitPerfect.active && reverb > 0.001f) {
                    Text(
                        text = stringResource(R.string.ab_loop_bit_perfect_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFFFD180),
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }

            // A–B Section Loop card.
            val canLoopTrack = !trackId.isNullOrBlank() && durationMs > AbLoop.MIN_SPAN_MS
            val loopForThisSong = abLoop.trackId == trackId
            val loopStart = abLoop.startMs?.takeIf { loopForThisSong }
            val loopEnd = abLoop.endMs?.takeIf { loopForThisSong }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(EFFECTS_CARD_SHAPE)
                    .background(Color.White.copy(alpha = 0.06f))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = SfIcons.Cached,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.ab_loop_title),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                        )
                    }
                    if (loopForThisSong && loopStart != null) {
                        TextButton(
                            onClick = {
                                haptics.play(Haptic.Tap)
                                AbLoop.clear()
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.ab_loop_clear),
                                color = Color(0xFFFF8A80),
                            )
                        }
                    }
                }

                val statusText = when {
                    loopForThisSong && loopStart != null && loopEnd != null && abLoop.enabled ->
                        stringResource(
                            R.string.ab_loop_active_range,
                            formatEffectTime(loopStart),
                            formatEffectTime(loopEnd),
                        )
                    loopForThisSong && loopStart != null ->
                        stringResource(R.string.ab_loop_need_b, formatEffectTime(loopStart))
                    else -> stringResource(R.string.ab_loop_inactive)
                }
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.72f),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FilledTonalButton(
                        enabled = canLoopTrack,
                        onClick = {
                            val id = trackId ?: return@FilledTonalButton
                            haptics.play(Haptic.Select)
                            AbLoop.setPointA(id, positionMs)
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = stringResource(R.string.ab_loop_set_a),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        enabled = canLoopTrack,
                        onClick = {
                            val id = trackId ?: return@OutlinedButton
                            haptics.play(Haptic.Select)
                            AbLoop.setPointB(id, positionMs)
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = stringResource(R.string.ab_loop_set_b),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EffectSliderHeader(
    label: String,
    valueText: String,
    canReset: Boolean,
    onReset: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = Color.White,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (canReset) {
                TextButton(
                    onClick = onReset,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Text(
                        text = stringResource(R.string.audio_effects_reset),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.75f),
                    )
                }
            }
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                )
            }
        }
    }
}

@Composable
private fun effectSliderColors() = SliderDefaults.colors(
    thumbColor = Color.White,
    activeTrackColor = Color.White,
    inactiveTrackColor = Color.White.copy(alpha = 0.22f),
)

private fun formatEffectTime(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1_000L).toInt()
    val min = totalSec / 60
    val sec = totalSec % 60
    return String.format(Locale.US, "%d:%02d", min, sec)
}
