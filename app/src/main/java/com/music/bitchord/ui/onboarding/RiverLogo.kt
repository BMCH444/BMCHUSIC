package com.music.bitchord.ui.onboarding

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.painterResource
import com.music.bitchord.R
import com.music.bitchord.ui.components.LocalStill

/** One stroke of the river, as in `rivo_logo.xml`, and when in the drawing of it it runs. */
private class Reach(data: String, val brush: Brush, val from: Float, val to: Float) {
    private val measure = PathMeasure().apply { setPath(PathParser().parsePathString(data).toPath(), false) }

    fun upTo(at: Float): Path = Path().also {
        measure.getSegment(0f, measure.length * ((at - from) / (to - from)).coerceIn(0f, 1f), it, true)
    }
}

/** The logo, the river running into it as it is first shown. */
@Composable
internal fun RiverLogo(modifier: Modifier = Modifier) {
    val run = remember { Animatable(0f) }
    val still = LocalStill.current
    LaunchedEffect(still) { if (still) run.snapTo(1f) else run.animateTo(1f, tween(1_300, delayMillis = 200, easing = FastOutSlowInEasing)) }
    val reaches = remember {
        listOf(
            Reach(
                "M58,150V88a34,34 0 0 1 34,-34h16a29,29 0 0 1 0,58H94",
                Brush.linearGradient(listOf(Color.White, Color(0xFFA9E6F4)), Offset(58f, 54f), Offset(137f, 150f)),
                0f, 0.7f,
            ),
            Reach(
                "M94,112c26,0 22,36 42,38 12,1 16,-8 24,-10",
                Brush.linearGradient(listOf(Color(0xFFCDF3FB), Color.White), Offset(94f, 112f), Offset(160f, 150f)),
                0.7f, 1f,
            ),
        )
    }
    Box(modifier.clip(RoundedCornerShape(percent = 23))) {
        Image(painterResource(R.drawable.ic_launcher_background), contentDescription = null, Modifier.fillMaxSize())
        Canvas(Modifier.fillMaxSize()) {
            scale(size.width / 200f, Offset.Zero) {
                reaches.filter { run.value > it.from }.forEach {
                    drawPath(it.upTo(run.value), it.brush, style = Stroke(25f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
        }
    }
}
