package com.music.bitchord.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

// Quiet stand-ins for what is still loading, the size of what will replace
// them, so nothing jumps when it lands. They breathe rather than shimmer.

@Composable
private fun Block(modifier: Modifier, shape: Shape = MaterialTheme.shapes.extraSmall) {
    val color = MaterialTheme.colorScheme.onBackground
    val alpha = rememberInfiniteTransition(label = "skeleton")
        .animateFloat(1f, 0.45f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "skeletonAlpha")
    Box(modifier.clip(shape).drawBehind { drawRect(color, alpha = 0.14f * alpha.value) })
}

@Composable
private fun RowSkeleton(index: Int) {
    Row(
        Modifier.fillMaxWidth().height(64.dp).padding(horizontal = PAGE_GUTTER),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Block(Modifier.size(ROW_COVER), MaterialTheme.shapes.small)
        Spacer(Modifier.width(14.dp))
        Column {
            Block(Modifier.fillMaxWidth(LINE_WIDTHS[index % LINE_WIDTHS.size]).height(14.dp))
            Spacer(Modifier.height(8.dp))
            Block(Modifier.fillMaxWidth(LINE_WIDTHS[index % LINE_WIDTHS.size] * 0.6f).height(11.dp))
        }
    }
}

private val LINE_WIDTHS = listOf(0.7f, 0.5f, 0.6f, 0.8f)

@Composable
private fun ShelfSkeleton() {
    Column(Modifier.padding(bottom = 18.dp).clipToBounds()) {
        Box(Modifier.height(48.dp).padding(horizontal = PAGE_GUTTER), contentAlignment = Alignment.CenterStart) {
            Block(Modifier.width(140.dp).height(18.dp))
        }
        Row(Modifier.padding(start = PAGE_GUTTER), horizontalArrangement = Arrangement.spacedBy(GRID_SPACING)) {
            repeat(2) {
                Column {
                    Block(Modifier.size(SHELF_CARD_WIDTH), MaterialTheme.shapes.medium)
                    Spacer(Modifier.height(10.dp))
                    Block(Modifier.width(100.dp).height(13.dp))
                }
            }
            Block(Modifier.weight(1f).height(SHELF_CARD_WIDTH), MaterialTheme.shapes.medium)
        }
    }
}

fun LazyListScope.songListSkeleton(count: Int = 8) {
    items(count, key = { "skeleton:song:$it" }) { RowSkeleton(it) }
}

fun LazyListScope.feedSkeleton(shelves: Int = 3) {
    items(shelves, key = { "skeleton:shelf:$it" }) { ShelfSkeleton() }
}
