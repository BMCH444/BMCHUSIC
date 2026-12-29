package com.music.bitchord.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.withSaveLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.decode.DataSource
import com.music.bitchord.ui.icons.AppIcons
import com.music.bitchord.ui.theme.Ice
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * A cover, standing on a soft tile with [icon] until it loads.
 *
 * Coil does not retry a failed request, so one dropped connection would leave
 * the tile up for good; three spaced tries cover that without spinning offline.
 */
@Composable
fun Cover(
    url: String?,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.small,
    noteSize: Dp = 22.dp,
    icon: ImageVector = AppIcons.MusicNote,
) {
    var loaded by remember(url) { mutableStateOf(false) }
    var attempt by remember(url) { mutableIntStateOf(0) }
    var fetched by remember(url) { mutableStateOf(false) }
    var failed by remember(url) { mutableStateOf(false) }
    LaunchedEffect(url, failed) {
        if (url == null || !failed || attempt >= COVER_RETRIES) return@LaunchedEffect
        delay(COVER_RETRY_DELAY_MS)
        failed = false
        attempt++
    }
    // One that had to be fetched comes up softly; one already at hand is simply there.
    val shown = animateFloatAsState(if (loaded) 1f else 0f, if (fetched && !LocalStill.current) tween(260) else snap(), label = "cover")
    Box(
        modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (!loaded) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(noteSize),
            )
        }
        if (url != null) {
            androidx.compose.runtime.key(attempt) {
                AsyncImage(
                    model = url,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onSuccess = {
                        fetched = it.result.dataSource != DataSource.MEMORY_CACHE
                        loaded = true
                    },
                    onError = { failed = true },
                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = shown.value },
                )
            }
        }
    }
}

/** A cover for what has no picture of its own, such as the liked songs: [icon] on a bright tile. */
@Composable
fun IconTile(icon: ImageVector, modifier: Modifier = Modifier, shape: Shape = MaterialTheme.shapes.small, size: Dp = 26.dp) {
    Box(
        modifier.clip(shape).background(Brush.linearGradient(listOf(Ice.Glow, Color(0xFF4D86C6)))),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription = null, tint = Color(0xFF0D2438), modifier = Modifier.size(size)) }
}

private const val COVER_RETRIES = 3
private const val COVER_RETRY_DELAY_MS = 3_000L

/**
 * Fades what it is on as a whole. Words take this rather than a see-through colour:
 * joined Arabic letters overlap, and would show a brighter spot at every join.
 */
fun Modifier.faded(alpha: Float): Modifier = drawWithContent { fadedLayer(alpha) { drawContent() } }

/** Draws [content] into a layer [alpha] strong, with room around it for tails and dots that reach out of their line. */
internal inline fun DrawScope.fadedLayer(alpha: Float, content: () -> Unit) {
    if (alpha >= 1f) return content()
    drawContext.canvas.withSaveLayer(size.toRect().inflate(16.dp.toPx()), Paint().also { it.alpha = alpha }) { content() }
}

/** What an [AppSheet] draws in: a column that can also send its own sheet away. */
class SheetScope internal constructor(column: ColumnScope, private val onClose: () -> Unit) : ColumnScope by column {
    /** Slides the sheet down, then reports it dismissed. */
    fun close() = onClose()

    /** The usual row of a menu: does its work and takes the sheet with it. */
    fun closing(action: () -> Unit): () -> Unit = {
        action()
        close()
    }
}

/** The one bottom sheet: menus, choices and small tools all open in it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    scrolls: Boolean = true,
    content: @Composable SheetScope.() -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val dismiss by rememberUpdatedState(onDismiss)
    val close = remember(state, scope) {
        { scope.launch { state.hide() }.invokeOnCompletion { dismiss() }; Unit }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        sheetState = state,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = MaterialTheme.colorScheme.outlineVariant) },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .then(if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier)
                .navigationBarsPadding()
                .padding(bottom = 12.dp),
        ) {
            if (title != null) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 8.dp),
                )
            }
            SheetScope(this, close).content()
        }
    }
}

/** One action or one choice in an [AppSheet]. */
@Composable
fun SheetRow(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    description: String? = null,
    value: String? = null,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    labelColor: Color = MaterialTheme.colorScheme.onSurface,
    enabled: Boolean = true,
    selected: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    val alpha = if (enabled) 1f else 0.4f
    Row(
        modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = tint.copy(alpha = alpha), modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(18.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (selected) MaterialTheme.colorScheme.primary else labelColor,
                modifier = Modifier.faded(alpha),
            )
            if (!description.isNullOrBlank()) {
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (value != null) {
            Spacer(Modifier.width(12.dp))
            Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
        if (selected) {
            Spacer(Modifier.width(12.dp))
            Icon(AppIcons.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}
