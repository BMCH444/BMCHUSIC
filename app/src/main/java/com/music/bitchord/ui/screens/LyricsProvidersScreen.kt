package com.music.bitchord.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.lyrics.LyricsRepository
import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.LyricsProviderState
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.icons.SfIcons

private const val SWAP_THRESHOLD = 0.6f

/**
 * Dedicated Settings → Lyrics → Lyrics Providers screen managing all offered
 * lyrics providers (`lrc.red`, `BiniLyrics`, `BetterLyrics`,
 * `BetterLyrics Portato`, `LyricsPlus`, `Unison`, `KuGou`, `LRCLIB`, etc.),
 * global preferred provider pinning, automatic fallback order, word-by-word
 * priority, per-song remembered selections, and reset to defaults.
 */
@Composable
fun LyricsProvidersScreen(
    providerStates: Map<LyricsSource, LyricsProviderState> = emptyMap(),
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val enabledSources by AppSettings.lyricsSources.collectAsStateWithLifecycle()
    val savedOrder by AppSettings.lyricsSourceOrder.collectAsStateWithLifecycle()
    val preferredProvider by AppSettings.preferredLyricsProvider.collectAsStateWithLifecycle()
    val prioritizeSyllableSync by AppSettings.prioritizeSyllableSync.collectAsStateWithLifecycle()
    val songProviders by AppSettings.songLyricsProviders.collectAsStateWithLifecycle()

    val orderedSources = remember(savedOrder) { LyricsSource.ordered(savedOrder) }
    var preferredExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding),
    ) {
        SettingsPageTitle(stringResource(R.string.lyrics_providers))

        SettingsGroup(
            header = stringResource(R.string.preferred_lyrics_provider),
            footer = stringResource(R.string.preferred_lyrics_provider_subtitle),
            topSpacing = 0.dp,
        ) {
            SettingsRow(
                icon = if (preferredProvider != null) SfIcons.StarFill else SfIcons.Star,
                title = stringResource(R.string.preferred_lyrics_provider),
                value = preferredProvider?.label
                    ?: stringResource(R.string.preferred_lyrics_provider_auto),
                onClick = { preferredExpanded = !preferredExpanded },
            )
            AnimatedVisibility(visible = preferredExpanded) {
                Column(Modifier.fillMaxWidth()) {
                    RowDivider()
                    PreferredOptionRow(
                        label = stringResource(R.string.preferred_lyrics_provider_auto),
                        selected = preferredProvider == null,
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            AppSettings.setPreferredLyricsProvider(null)
                            LyricsRepository.clearCache()
                            preferredExpanded = false
                        },
                    )
                    orderedSources.forEach { source ->
                        RowDivider()
                        PreferredOptionRow(
                            label = source.label,
                            selected = preferredProvider == source,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                AppSettings.setPreferredLyricsProvider(source)
                                LyricsRepository.clearCache()
                                preferredExpanded = false
                            },
                        )
                    }
                }
            }
        }

        SettingsGroup(topSpacing = 22.dp) {
            val syllableTitle = stringResource(R.string.prioritize_syllable_lyrics)
            SettingsRow(
                icon = SfIcons.AutoAwesome,
                title = syllableTitle,
                subtitle = stringResource(R.string.prioritize_syllable_lyrics_subtitle),
                trailing = {
                    IosSwitch(
                        checked = prioritizeSyllableSync,
                        onCheckedChange = { enabled ->
                            AppSettings.setPrioritizeSyllableSync(enabled)
                            LyricsRepository.clearCache()
                        },
                    )
                },
                onClick = {
                    AppSettings.setPrioritizeSyllableSync(!prioritizeSyllableSync)
                    LyricsRepository.clearCache()
                },
            )
        }

        SettingsGroup(
            header = stringResource(R.string.lyrics_providers),
            footer = stringResource(R.string.lyrics_providers_order_footer),
        ) {
            var dragged by remember { mutableStateOf<LyricsSource?>(null) }
            var liveOrder by remember(orderedSources) { mutableStateOf(orderedSources) }
            var totalDrag by remember { mutableFloatStateOf(0f) }
            var startIndex by remember { mutableIntStateOf(0) }
            val heights = remember { mutableStateMapOf<LyricsSource, Float>() }
            var lockedHeights by remember { mutableStateOf<Map<LyricsSource, Float>>(emptyMap()) }
            var slotShift by remember { mutableFloatStateOf(0f) }

            val commitOrder: (List<LyricsSource>) -> Unit = { next ->
                AppSettings.setLyricsSourceOrder(next)
                LyricsRepository.clearCache()
            }

            liveOrder.forEachIndexed { index, source ->
                key(source) {
                    val isDragging = source == dragged
                    val isEnabled = source in enabledSources
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isDragging) 1f else 0f)
                            .onSizeChanged { heights[source] = it.height.toFloat() }
                            .graphicsLayer {
                                translationY = if (isDragging) totalDrag - slotShift else 0f
                            },
                    ) {
                        ProviderPriorityRow(
                            rank = index + 1,
                            source = source,
                            enabled = isEnabled,
                            isPreferred = preferredProvider == source,
                            canMoveUp = index > 0,
                            canMoveDown = index < liveOrder.lastIndex,
                            state = providerStates[source],
                            onMoveUp = {
                                if (index > 0) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val next = liveOrder.toMutableList().apply {
                                        add(index - 1, removeAt(index))
                                    }
                                    liveOrder = next
                                    commitOrder(next)
                                }
                            },
                            onMoveDown = {
                                if (index < liveOrder.lastIndex) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val next = liveOrder.toMutableList().apply {
                                        add(index + 1, removeAt(index))
                                    }
                                    liveOrder = next
                                    commitOrder(next)
                                }
                            },
                            onToggle = { checked ->
                                val nextEnabled = if (checked) enabledSources + source else enabledSources - source
                                AppSettings.setLyricsSources(nextEnabled)
                                if (!checked && preferredProvider == source) {
                                    AppSettings.setPreferredLyricsProvider(null)
                                }
                                LyricsRepository.clearCache()
                            },
                            dragHandle = {
                                val latestOrder by rememberUpdatedState(liveOrder)
                                val latestOrderedSources by rememberUpdatedState(orderedSources)
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .pointerInput(source) {
                                            detectDragGestures(
                                                onDragStart = {
                                                    val current = latestOrder
                                                    dragged = source
                                                    totalDrag = 0f
                                                    slotShift = 0f
                                                    startIndex = current.indexOf(source).coerceAtLeast(0)
                                                    lockedHeights = heights.toMap()
                                                },
                                                onDrag = { change, delta ->
                                                    change.consume()
                                                    val height = { src: LyricsSource -> lockedHeights[src] ?: 0f }
                                                    val current = latestOrder
                                                    var at = current.indexOf(source)
                                                    if (at < 0 || lockedHeights.isEmpty()) return@detectDragGestures
                                                    val others = current.filterNot { it == source }
                                                    totalDrag = (totalDrag + delta.y).coerceIn(
                                                        -others.take(startIndex).sumOf { height(it).toDouble() }.toFloat(),
                                                        others.drop(startIndex).sumOf { height(it).toDouble() }.toFloat(),
                                                    )
                                                    var working = current
                                                    while (true) {
                                                        val offset = totalDrag - slotShift
                                                        val below = working.getOrNull(at + 1)?.let(height)
                                                        val above = working.getOrNull(at - 1)?.let(height)
                                                        if (below != null && below > 0f && offset > below * SWAP_THRESHOLD) {
                                                            working = working.toMutableList().apply {
                                                                add(at + 1, removeAt(at))
                                                            }
                                                            liveOrder = working
                                                            slotShift += below
                                                            at++
                                                        } else if (above != null && above > 0f && offset < -above * SWAP_THRESHOLD) {
                                                            working = working.toMutableList().apply {
                                                                add(at - 1, removeAt(at))
                                                            }
                                                            liveOrder = working
                                                            slotShift -= above
                                                            at--
                                                        } else {
                                                            break
                                                        }
                                                    }
                                                },
                                                onDragEnd = {
                                                    dragged = null
                                                    totalDrag = 0f
                                                    slotShift = 0f
                                                    commitOrder(latestOrder)
                                                },
                                                onDragCancel = {
                                                    dragged = null
                                                    totalDrag = 0f
                                                    slotShift = 0f
                                                    liveOrder = latestOrderedSources
                                                },
                                            )
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = SfIcons.DragHandle,
                                        contentDescription = stringResource(R.string.drag_to_reorder),
                                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.42f),
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            },
                        )
                        if (index < liveOrder.lastIndex) RowDivider()
                    }
                }
            }
        }

        SettingsGroup(topSpacing = 22.dp) {
            SettingsRow(
                icon = SfIcons.History,
                title = stringResource(R.string.lyrics_providers_remembered_songs),
                subtitle = stringResource(R.string.lyrics_providers_remembered_count, songProviders.size),
                trailing = {
                    val hasSaved = songProviders.isNotEmpty()
                    Text(
                        text = stringResource(R.string.lyrics_providers_clear_remembered),
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                        color = if (hasSaved) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        },
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(enabled = hasSaved) {
                                AppSettings.clearSongLyricsProviders()
                                LyricsRepository.clearCache()
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                },
            )
            RowDivider()
            DestructiveRow(
                label = stringResource(R.string.reset_to_default_priorities),
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    AppSettings.resetLyricsSourceSettings()
                    LyricsRepository.clearCache()
                },
            )
        }

        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun PreferredOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(start = ROW_INSET + 12.dp, end = ROW_INSET, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (selected) {
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = SfIcons.Check,
                contentDescription = stringResource(R.string.selected),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun ProviderPriorityRow(
    rank: Int,
    source: LyricsSource,
    enabled: Boolean,
    isPreferred: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    state: LyricsProviderState?,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onToggle: (Boolean) -> Unit,
    dragHandle: @Composable () -> Unit,
) {
    val contentAlpha = if (enabled) 1f else 0.52f
    val syncLabel = when {
        source.wordSynced -> stringResource(R.string.lyrics_word_synced_badge)
        source == LyricsSource.GENIUS -> stringResource(R.string.lyrics_plain_badge)
        else -> stringResource(R.string.lyrics_line_synced_badge)
    }
    val statusLabel: Pair<String, Color>? = when (state) {
        LyricsProviderState.FOUND ->
            stringResource(R.string.lyrics_provider_status_found) to Color(0xFF34C759)
        LyricsProviderState.FETCHING ->
            stringResource(R.string.lyrics_provider_status_fetching) to MaterialTheme.colorScheme.primary
        LyricsProviderState.ERROR ->
            stringResource(R.string.lyrics_provider_status_error) to Color(0xFFFF6B6B)
        LyricsProviderState.NOT_FOUND ->
            stringResource(R.string.lyrics_provider_status_not_found) to MaterialTheme.colorScheme.onSurfaceVariant
        LyricsProviderState.NOT_FETCHED, null -> null
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!enabled) }
            .heightIn(min = 58.dp)
            .padding(horizontal = ROW_INSET, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        dragHandle()
        Spacer(Modifier.width(8.dp))
        Text(
            text = "$rank",
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .width(20.dp)
                .alpha(contentAlpha),
        )
        Spacer(Modifier.width(6.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .alpha(contentAlpha),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = source.label,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = if (isPreferred) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (isPreferred) {
                    Icon(
                        imageVector = SfIcons.StarFill,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = syncLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                statusLabel?.let { (text, tint) ->
                    Text(
                        text = text,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = tint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        IconButton(
            onClick = onMoveUp,
            enabled = canMoveUp,
            modifier = Modifier.size(30.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowUp,
                contentDescription = stringResource(R.string.lyrics_move_up),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                    alpha = if (canMoveUp) 0.85f else 0.25f,
                ),
                modifier = Modifier.size(18.dp),
            )
        }
        IconButton(
            onClick = onMoveDown,
            enabled = canMoveDown,
            modifier = Modifier.size(30.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.KeyboardArrowDown,
                contentDescription = stringResource(R.string.lyrics_move_down),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                    alpha = if (canMoveDown) 0.85f else 0.25f,
                ),
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(4.dp))
        IosSwitch(
            checked = enabled,
            onCheckedChange = onToggle,
        )
    }
}
