package com.music.bitchord.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.account_and_settings
import com.music.bitchord.sharedui.resources.back
import com.music.bitchord.sharedui.resources.like
import com.music.bitchord.sharedui.resources.pause
import com.music.bitchord.sharedui.resources.play
import com.music.bitchord.sharedui.resources.remove_from_liked
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.icons.AppIcons
import com.music.bitchord.ui.theme.glass
import kotlin.math.abs
import org.jetbrains.compose.resources.stringResource

/** The top of a tab: who is listening, what the tab is, and its few actions. */
@Composable
fun TabHeader(
    title: String,
    avatarUrl: String?,
    onAvatar: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 64.dp).padding(start = PAGE_GUTTER - 6.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClickLabel = stringResource(Res.string.account_and_settings), onClick = onAvatar)
                .padding(6.dp),
        ) {
            Cover(avatarUrl, Modifier.fillMaxSize(), CircleShape, icon = AppIcons.Person)
        }
        Spacer(Modifier.width(6.dp))
        Text(
            title,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        actions()
    }
}

/** The bar over a page that was opened from another one. */
@Composable
fun PageTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 60.dp).padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BackButton(onBack)
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 4.dp).semantics { heading() },
        )
        actions()
    }
}

@Composable
fun BackButton(onBack: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onBack, modifier) { Icon(AppIcons.ArrowBack, contentDescription = stringResource(Res.string.back)) }
}

/** Choices side by side, of which one holds. */
@Composable
fun ChipRow(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    LazyRow(
        modifier,
        contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(labels) { index, label -> Chip(label, index == selected, { onSelect(index) }) }
    }
}

@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val glass = MaterialTheme.glass
    Box(
        modifier
            .heightIn(min = 48.dp)
            .padding(vertical = 6.dp)
            .then(if (selected) Modifier.clip(CircleShape).background(glass.button) else Modifier.glass(CircleShape))
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 36.dp)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) glass.onButton else MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
        )
    }
}

/** A round pane with one thing to do on it. */
@Composable
fun GlassButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, active: Boolean = false, enabled: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.size(48.dp).glass(CircleShape).clickable(enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = label,
            tint = if (active) colors.primary else colors.onBackground.copy(alpha = if (enabled) 1f else 0.4f),
            modifier = Modifier.size(23.dp),
        )
    }
}

/** The big round button that plays: the brightest thing on its page. */
@Composable
fun PlayButton(isPlaying: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 58.dp, isLoading: Boolean = false, enabled: Boolean = true) {
    val glass = MaterialTheme.glass
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = if (enabled) glass.button else glass.button.copy(alpha = 0.4f),
        contentColor = glass.onButton,
        modifier = modifier.size(size),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (isLoading) {
                CircularProgressIndicator(Modifier.size(size * 0.42f), color = glass.onButton, strokeWidth = 3.dp)
            } else {
                Icon(
                    if (isPlaying) AppIcons.Pause else AppIcons.Play,
                    stringResource(if (isPlaying) Res.string.pause else Res.string.play),
                    Modifier.size(size * 0.56f),
                )
            }
        }
    }
}

class BottomTab(val label: String, val icon: ImageVector, val selectedIcon: ImageVector = icon)

@Composable
fun BottomTabBar(tabs: List<BottomTab>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, backdrop: Backdrop? = null) {
    Row(
        modifier.fillMaxWidth().height(66.dp).frosted(backdrop, RoundedCornerShape(30.dp)).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEachIndexed { index, tab ->
            val active = index == selected
            val tint = if (active) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .selectable(active, role = Role.Tab) { onSelect(index) }
                    .padding(vertical = 7.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(if (active) tab.selectedIcon else tab.icon, contentDescription = null, tint = tint, modifier = Modifier.size(25.dp))
                Text(tab.label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
            }
        }
    }
}

class MiniPlayerActions(
    val open: () -> Unit,
    val playPause: () -> Unit,
    val next: () -> Unit,
    val previous: () -> Unit,
    val toggleLike: () -> Unit,
)

/** What is playing, one tap or one pull away from the full player, and one sideways swipe from the next song. */
@Composable
fun MiniPlayer(
    song: Song,
    isPlaying: Boolean,
    isLoading: Boolean,
    /** Null where the track cannot be liked. */
    liked: Boolean?,
    progress: () -> Float,
    actions: MiniPlayerActions,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
) {
    val current by rememberUpdatedState(actions)
    val haptics = rememberHaptics()
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    Row(
        modifier
            .fillMaxWidth()
            .frosted(backdrop, shape)
            .drawBehind {
                val at = progress().coerceIn(0f, 1f)
                val inset = 22.dp.toPx()
                val thick = 2.5.dp.toPx()
                val width = size.width - inset * 2
                val y = size.height - thick / 2
                drawLine(colors.onBackground.copy(alpha = 0.12f), Offset(inset, y), Offset(inset + width, y), thick, StrokeCap.Round)
                // Time runs left to right whatever the language.
                if (at > 0f) drawLine(colors.primary, Offset(inset, y), Offset(inset + width * at, y), thick, StrokeCap.Round)
            }
            .pointerInput(Unit) {
                var pulled = Offset.Zero
                detectDragGestures(
                    onDragStart = { pulled = Offset.Zero },
                    onDragEnd = {
                        when {
                            abs(pulled.y) > abs(pulled.x) -> if (pulled.y < -24.dp.toPx()) current.open()
                            pulled.x < -56.dp.toPx() -> { haptics.play(Haptic.SkipNext); current.next() }
                            pulled.x > 56.dp.toPx() -> { haptics.play(Haptic.SkipPrevious); current.previous() }
                        }
                    },
                ) { change, delta ->
                    change.consume()
                    pulled += delta
                }
            }
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = actions.open)
            .padding(start = 9.dp, end = 5.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(song.artworkAt(ROW_ART_PX), Modifier.size(46.dp), RoundedCornerShape(15.dp))
        Spacer(Modifier.width(12.dp))
        AnimatedContent(
            targetState = song.title to song.artist,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "miniPlayerTrack",
            modifier = Modifier.weight(1f),
        ) { (title, artist) ->
            Column {
                Text(title, style = MaterialTheme.typography.titleSmall, color = colors.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(artist, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (liked != null) LikeButton(liked, actions.toggleLike, size = 23.dp)
        IconButton(onClick = actions.playPause) {
            if (isLoading) {
                CircularProgressIndicator(Modifier.size(20.dp), color = colors.onBackground, strokeWidth = 2.dp)
            } else {
                Icon(
                    if (isPlaying) AppIcons.Pause else AppIcons.Play,
                    contentDescription = stringResource(if (isPlaying) Res.string.pause else Res.string.play),
                    tint = colors.onBackground,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
    }
}

@Composable
fun LikeButton(liked: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier, size: Dp = 27.dp) {
    val haptics = rememberHaptics()
    IconButton(onClick = { haptics.play(if (liked) Haptic.ToggleOff else Haptic.ToggleOn); onToggle() }, modifier) {
        Icon(
            if (liked) AppIcons.HeartFilled else AppIcons.Heart,
            contentDescription = stringResource(if (liked) Res.string.remove_from_liked else Res.string.like),
            tint = if (liked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.size(size),
        )
    }
}
