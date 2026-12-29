package com.music.bitchord.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.compose.asPainter
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import com.music.bitchord.ui.theme.PageLight
import com.music.bitchord.ui.theme.glass
import com.music.bitchord.ui.theme.isNight
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The page light a cover gives off, moving over from the last one. The app's own until there is a cover. */
@Composable
fun rememberCoverLight(url: String?, still: Boolean = false): () -> PageLight {
    val night = MaterialTheme.colorScheme.isNight
    val plain = MaterialTheme.glass.light
    val context = LocalPlatformContext.current
    val known = url?.let { COVER_COLORS[it] }
    var from by remember(night) { mutableStateOf(known?.toLight(night) ?: plain) }
    var to by remember(night) { mutableStateOf(from) }
    val moved = remember(night) { Animatable(1f) }
    LaunchedEffect(url, night) {
        val next = url?.let { coverColors(context, it) }?.toLight(night) ?: plain
        if (next == to) return@LaunchedEffect
        from = lerp(from, to, moved.value)
        to = next
        moved.snapTo(if (still) 1f else 0f)
        moved.animateTo(1f, tween(600))
    }
    return remember(night) { { lerp(from, to, moved.value) } }
}

private fun lerp(from: PageLight, to: PageLight, at: Float): PageLight = when (at) {
    0f -> from
    1f -> to
    else -> PageLight(lerp(from.page, to.page, at), from.lights.zip(to.lights) { a, b -> lerp(a, b, at) })
}

/** For a cover that is the top of its page: shades the top with [shade], for what is over it, and dissolves the bottom. */
fun Modifier.meltingAway(shade: Color): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithCache {
        val top = Brush.verticalGradient(listOf(shade.copy(alpha = 0.55f), shade.copy(alpha = 0f)), endY = 130.dp.toPx())
        val melt = Brush.verticalGradient(0.56f to Color.Black, 0.8f to Color.Black.copy(alpha = 0.42f), 1f to Color.Transparent)
        onDrawWithContent {
            drawContent()
            drawRect(top)
            drawRect(melt, blendMode = BlendMode.DstIn)
        }
    }

/** The colours of the last covers looked at, whole and by quarter. */
private val COVER_COLORS = object : LinkedHashMap<String, List<Color>>(32, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Color>>) = size > 60

    @Synchronized override fun get(key: String) = super.get(key)

    @Synchronized override fun put(key: String, value: List<Color>) = super.put(key, value)
}

private suspend fun coverColors(context: PlatformContext, url: String): List<Color>? {
    COVER_COLORS[url]?.let { return it }
    return withContext(Dispatchers.Default) {
        try {
            val request = ImageRequest.Builder(context).data(url).size(64).readable().build()
            val image = (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image ?: return@withContext null
            val painter = image.asPainter(context)
            val small = ImageBitmap(GRID, GRID)
            val area = Size(GRID.toFloat(), GRID.toFloat())
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(small), area) { with(painter) { draw(area) } }
            val pixels = IntArray(GRID * GRID).also { small.readPixels(it) }
            coverColorsOf(pixels, GRID).also { COVER_COLORS[url] = it }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
}

private const val GRID = 12

/** The average of [pixels], [side] to a row, then of its top left, top right, bottom right and bottom left. */
internal fun coverColorsOf(pixels: IntArray, side: Int): List<Color> {
    val half = side / 2
    fun average(xs: IntRange, ys: IntRange): Color {
        var r = 0f
        var g = 0f
        var b = 0f
        var weights = 0f
        for (y in ys) for (x in xs) {
            val c = Color(pixels[y * side + x])
            // Strong colours count for more: a small bright shape is what a cover is remembered by.
            val weight = 0.15f + (maxOf(c.red, c.green, c.blue) - minOf(c.red, c.green, c.blue))
            r += c.red * weight
            g += c.green * weight
            b += c.blue * weight
            weights += weight
        }
        return Color(r / weights, g / weights, b / weights)
    }
    val low = 0 until half
    val high = half until side
    return listOf(average(0 until side, 0 until side), average(low, low), average(high, low), average(high, high), average(low, high))
}

/** Dark enough by night, and pale enough by day, for words to be read on whatever the cover is. */
internal fun List<Color>.toLight(night: Boolean): PageLight {
    val (whole, topLeft, topRight, bottomRight) = this
    val bottomLeft = last()
    fun tone(color: Color, lightness: ClosedFloatingPointRange<Float>, strongest: Float): Color {
        val (hue, saturation, light) = color.hsl()
        return Color.hsl(hue, (saturation * 1.15f).coerceAtMost(strongest), lightness.start + (lightness.endInclusive - lightness.start) * light)
    }
    return if (night) {
        PageLight(
            tone(whole, 0.09f..0.17f, 0.6f),
            listOf(topLeft, topRight, bottomRight, bottomLeft, whole).map { tone(it, 0.15f..0.4f, 0.7f).dimmed() },
        )
    } else {
        PageLight(
            tone(whole, 0.88f..0.94f, 0.5f),
            listOf(topLeft, topRight, bottomRight, bottomLeft, whole).map { tone(it, 0.76f..0.9f, 0.7f) },
        )
    }
}

/** Yellows and greens are far brighter than a blue of the same lightness, and white words need them darker. */
private fun Color.dimmed(): Color {
    var color = this
    while (color.luminance() > BRIGHTEST) color = lerp(color, Color.Black, 0.08f)
    return color
}

private const val BRIGHTEST = 0.14f

private fun Color.hsl(): Triple<Float, Float, Float> {
    val max = maxOf(red, green, blue)
    val min = minOf(red, green, blue)
    val spread = max - min
    val light = (max + min) / 2f
    if (spread < 0.001f) return Triple(0f, 0f, light)
    val hue = when (max) {
        red -> ((green - blue) / spread).mod(6f)
        green -> (blue - red) / spread + 2f
        else -> (red - green) / spread + 4f
    } * 60f
    return Triple(hue.coerceIn(0f, 360f), (spread / (1f - kotlin.math.abs(2f * light - 1f))).coerceIn(0f, 1f), light)
}
