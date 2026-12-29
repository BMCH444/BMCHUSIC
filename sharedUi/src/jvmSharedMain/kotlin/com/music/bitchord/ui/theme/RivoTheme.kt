package com.music.bitchord.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.readex_pro
import org.jetbrains.compose.resources.Font

/** Dusk blue: the five colours every screen is built from. */
object Dusk {
    val Mist = Color(0xFFF0F3F6)
    val Ink = Color(0xFF233040)
    val Blue = Color(0xFF476A8A)
    val Haze = Color(0xFFD3DFE9)
    val Night = Color(0xFF1F2C3A)

    /** Quiet text on [Night]. */
    val NightMuted = Color(0xFF8FA3B7)
}

val LightColors: ColorScheme = lightColorScheme(
    primary = Dusk.Blue,
    onPrimary = Color.White,
    primaryContainer = Dusk.Haze,
    onPrimaryContainer = Dusk.Night,
    secondary = Dusk.Blue,
    onSecondary = Color.White,
    secondaryContainer = Dusk.Haze,
    onSecondaryContainer = Dusk.Night,
    tertiary = Dusk.Blue,
    onTertiary = Color.White,
    tertiaryContainer = Dusk.Haze,
    onTertiaryContainer = Dusk.Night,
    background = Dusk.Mist,
    onBackground = Dusk.Ink,
    surface = Dusk.Mist,
    onSurface = Dusk.Ink,
    surfaceVariant = Color(0xFFE1E8EE),
    onSurfaceVariant = Color(0xFF586879),
    surfaceTint = Color.Transparent,
    surfaceBright = Color.White,
    surfaceDim = Dusk.Haze,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF7F9FB),
    surfaceContainer = Color(0xFFE9EEF3),
    surfaceContainerHigh = Color(0xFFE1E8EE),
    surfaceContainerHighest = Dusk.Haze,
    inverseSurface = Dusk.Night,
    inverseOnSurface = Dusk.Mist,
    inversePrimary = Color(0xFF9CBBD6),
    outline = Color(0xFF8B9BAB),
    outlineVariant = Color(0xFFCBD6E0),
    error = Color(0xFFA8434A),
    onError = Color.White,
    errorContainer = Color(0xFFF3DCDD),
    onErrorContainer = Color(0xFF6B2328),
    scrim = Dusk.Night,
)

val NightColors: ColorScheme = darkColorScheme(
    primary = Color(0xFF9CBBD6),
    onPrimary = Color(0xFF14202C),
    primaryContainer = Color(0xFF34506A),
    onPrimaryContainer = Color(0xFFE0EAF3),
    secondary = Color(0xFF9CBBD6),
    onSecondary = Color(0xFF14202C),
    secondaryContainer = Color(0xFF34506A),
    onSecondaryContainer = Color(0xFFE0EAF3),
    tertiary = Color(0xFF9CBBD6),
    onTertiary = Color(0xFF14202C),
    tertiaryContainer = Color(0xFF34506A),
    onTertiaryContainer = Color(0xFFE0EAF3),
    background = Color(0xFF161F2A),
    onBackground = Color(0xFFE6ECF2),
    surface = Color(0xFF161F2A),
    onSurface = Color(0xFFE6ECF2),
    surfaceVariant = Color(0xFF283645),
    onSurfaceVariant = Color(0xFF9FB0C1),
    surfaceTint = Color.Transparent,
    surfaceBright = Color(0xFF324354),
    surfaceDim = Color(0xFF111922),
    surfaceContainerLowest = Color(0xFF111922),
    surfaceContainerLow = Color(0xFF1A2430),
    surfaceContainer = Dusk.Night,
    surfaceContainerHigh = Color(0xFF283645),
    surfaceContainerHighest = Color(0xFF324354),
    inverseSurface = Color(0xFFE6ECF2),
    inverseOnSurface = Dusk.Ink,
    inversePrimary = Dusk.Blue,
    outline = Color(0xFF6B7D8F),
    outlineVariant = Color(0xFF34465A),
    error = Color(0xFFF0A6A9),
    onError = Color(0xFF4A1519),
    errorContainer = Color(0xFF6B2C31),
    onErrorContainer = Color(0xFFF8DCDD),
    scrim = Color.Black,
)

/** Whether these are the night colours. */
val ColorScheme.isNight: Boolean get() = background != Dusk.Mist

private val RivoShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** One variable font covers Arabic and Latin; the system supplies every other script. */
@OptIn(ExperimentalTextApi::class)
@Composable
fun rivoFontFamily(): FontFamily = FontFamily(
    listOf(FontWeight.W400, FontWeight.W500, FontWeight.W600, FontWeight.W700).map { weight ->
        Font(
            Res.font.readex_pro,
            weight = weight,
            variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
        )
    },
)

/**
 * Line heights are stated for every size, and kept on the first and last lines
 * too: Arabic marks and dots reach past the room a Latin face leaves, and are
 * cut off without it. The extra all goes below, where the dots of a ي hang.
 */
private fun typography(family: FontFamily): Typography {
    val roomy = LineHeightStyle(LineHeightStyle.Alignment.Top, LineHeightStyle.Trim.None)
    fun style(size: TextUnit, line: TextUnit, weight: FontWeight) =
        TextStyle(fontFamily = family, fontSize = size, lineHeight = line, fontWeight = weight, lineHeightStyle = roomy)
    return Typography(
        displayLarge = style(32.sp, 44.sp, FontWeight.W700),
        displayMedium = style(30.sp, 42.sp, FontWeight.W700),
        displaySmall = style(28.sp, 40.sp, FontWeight.W700),
        headlineLarge = style(26.sp, 38.sp, FontWeight.W700),
        headlineMedium = style(22.sp, 32.sp, FontWeight.W600),
        headlineSmall = style(20.sp, 30.sp, FontWeight.W600),
        titleLarge = style(18.sp, 27.sp, FontWeight.W600),
        titleMedium = style(15.sp, 23.sp, FontWeight.W500),
        titleSmall = style(14.sp, 21.sp, FontWeight.W500),
        bodyLarge = style(15.sp, 23.sp, FontWeight.W400),
        bodyMedium = style(13.sp, 20.sp, FontWeight.W400),
        bodySmall = style(12.sp, 18.sp, FontWeight.W400),
        labelLarge = style(14.sp, 21.sp, FontWeight.W500),
        labelMedium = style(12.sp, 18.sp, FontWeight.W500),
        labelSmall = style(11.sp, 16.sp, FontWeight.W500),
    )
}

@Composable
fun RivoTheme(dark: Boolean, content: @Composable () -> Unit) {
    val family = rivoFontFamily()
    MaterialTheme(
        colorScheme = if (dark) NightColors else LightColors,
        typography = remember(family) { typography(family) },
        shapes = RivoShapes,
        content = content,
    )
}
