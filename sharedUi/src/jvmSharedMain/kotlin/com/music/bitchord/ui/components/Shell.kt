package com.music.bitchord.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.account_and_settings
import com.music.bitchord.sharedui.resources.back
import com.music.bitchord.sharedui.resources.like
import com.music.bitchord.sharedui.resources.play
import com.music.bitchord.sharedui.resources.remove_from_liked
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.icons.AppIcons
import com.music.bitchord.ui.theme.glass
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
            .springy()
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
        modifier.springy(0.9f).size(48.dp).glass(CircleShape).clickable(enabled, role = Role.Button, onClick = onClick),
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
        modifier = modifier.springy(0.92f).size(size),
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (isLoading) {
                CircularProgressIndicator(Modifier.size(size * 0.42f), color = glass.onButton, strokeWidth = 3.dp)
            } else {
                PlayPauseIcon(isPlaying, size * 0.56f)
            }
        }
    }
}

internal const val TRACK_SLIDE_MS = 320

/** One track pushing the last one out: the next comes in from the right, whatever the language, as the finger does. */
internal fun trackSlide(forward: Boolean, part: Int): ContentTransform {
    val side = if (forward) 1 else -1
    val into = slideInHorizontally(tween(TRACK_SLIDE_MS)) { side * it / part }
    val out = slideOutHorizontally(tween(TRACK_SLIDE_MS)) { -side * it / part }
    // Side by side, a whole width apart, they cover each other's place; words close together have to fade.
    return if (part == 1) into togetherWith out
    else (into + fadeIn(tween(TRACK_SLIDE_MS))) togetherWith (out + fadeOut(tween(TRACK_SLIDE_MS * 2 / 3)))
}

class BottomTab(val label: String, val icon: ImageVector, val selectedIcon: ImageVector = icon)

@Composable
fun BottomTabBar(tabs: List<BottomTab>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, backdrop: Backdrop? = null) {
    // A drop of light runs along to the tab that was picked.
    val at by animateFloatAsState(
        selected.toFloat(),
        if (LocalStill.current) snap() else spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow),
        label = "tab",
    )
    val glow = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.1f)
    Row(
        modifier
            .fillMaxWidth()
            .height(66.dp)
            .frosted(backdrop, RoundedCornerShape(30.dp))
            .padding(horizontal = 8.dp)
            .drawBehind {
                val slot = size.width / tabs.size
                val from = if (layoutDirection == LayoutDirection.Rtl) size.width - slot * (at + 1) else slot * at
                val inset = 4.dp.toPx()
                val high = size.height - 12.dp.toPx()
                drawRoundRect(glow, Offset(from + inset, 6.dp.toPx()), Size(slot - inset * 2, high), CornerRadius(high / 2))
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEachIndexed { index, tab ->
            val active = index == selected
            val tint = if (active) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant
            Column(
                Modifier
                    .weight(1f)
                    .springy(0.9f)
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
    /** The finger pulls the full player up by this many pixels, then lets go of it at some speed. */
    val pull: (Float) -> Unit,
    val letGo: (Float) -> Unit,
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
    val scope = rememberCoroutineScope()
    val slid = remember { Animatable(0f) }
    // Which way the track goes out: the way it was swiped, otherwise as if the next one pushed it.
    var forward by remember { mutableStateOf(true) }
    LaunchedEffect(song.videoId) {
        delay(TRACK_SLIDE_MS.toLong())
        forward = true
    }
    val still = LocalStill.current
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
                val speed = VelocityTracker()
                var pulled = Offset.Zero
                var upright: Boolean? = null
                fun settle() {
                    scope.launch { slid.animateTo(0f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow)) }
                }
                detectDragGestures(
                    onDragStart = {
                        pulled = Offset.Zero
                        upright = null
                        speed.resetTracking()
                    },
                    onDragCancel = {
                        if (upright == true) current.letGo(0f)
                        settle()
                    },
                    onDragEnd = {
                        when {
                            upright == true -> current.letGo(speed.calculateVelocity().y)
                            pulled.x < -56.dp.toPx() -> { forward = true; haptics.play(Haptic.SkipNext); current.next() }
                            pulled.x > 56.dp.toPx() -> { forward = false; haptics.play(Haptic.SkipPrevious); current.previous() }
                        }
                        settle()
                    },
                ) { change, delta ->
                    change.consume()
                    speed.addPosition(change.uptimeMillis, change.position)
                    pulled += delta
                    // The first move settles whether this is a pull or a swipe.
                    val pulling = upright ?: (abs(pulled.y) > abs(pulled.x)).also { upright = it }
                    if (pulling) current.pull(delta.y) else scope.launch { slid.snapTo(pulled.x * 0.6f) }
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
            transitionSpec = {
                if (still) EnterTransition.None togetherWith ExitTransition.None
                else trackSlide(forward, 3)
            },
            label = "miniPlayerTrack",
            modifier = Modifier
                .weight(1f)
                .graphicsLayer {
                    translationX = slid.value
                    alpha = 1f - (abs(slid.value) / size.width).coerceAtMost(0.7f)
                },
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
                CompositionLocalProvider(LocalContentColor provides colors.onBackground) { PlayPauseIcon(isPlaying, 30.dp) }
            }
        }
    }
}

@Composable
fun LikeButton(liked: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier, size: Dp = 27.dp) {
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val still = LocalStill.current
    val beat = remember { Animatable(1f) }
    val burst = remember { Animatable(1f) }
    val glow = MaterialTheme.colorScheme.primary
    fun celebrate() {
        scope.launch {
            beat.animateTo(0.7f, tween(80))
            beat.animateTo(1f, spring(Spring.DampingRatioHighBouncy, Spring.StiffnessMediumLow))
        }
        scope.launch {
            burst.snapTo(0f)
            burst.animateTo(1f, tween(520, easing = LinearOutSlowInEasing))
        }
    }
    IconButton(
        onClick = {
            haptics.play(if (liked) Haptic.ToggleOff else Haptic.ToggleOn)
            if (!liked && !still) celebrate()
            onToggle()
        },
        modifier,
    ) {
        Icon(
            if (liked) AppIcons.HeartFilled else AppIcons.Heart,
            contentDescription = stringResource(if (liked) Res.string.remove_from_liked else Res.string.like),
            tint = if (liked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
            modifier = Modifier
                .drawBehind {
                    val out = burst.value
                    if (out >= 1f) return@drawBehind
                    // Eight drops thrown out of the heart.
                    repeat(8) { drop ->
                        val angle = drop * PI.toFloat() / 4
                        val reach = this.size.width * (0.45f + 0.45f * out)
                        drawCircle(glow.copy(alpha = 1f - out), 2.4.dp.toPx() * (1f - out * 0.6f), center + Offset(cos(angle), sin(angle)) * reach)
                    }
                }
                .graphicsLayer {
                    scaleX = beat.value
                    scaleY = beat.value
                }
                .size(size),
        )
    }
}
