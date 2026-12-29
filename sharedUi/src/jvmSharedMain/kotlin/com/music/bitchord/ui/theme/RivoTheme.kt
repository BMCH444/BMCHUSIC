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

/** Ice over deep water: the colours every screen is built from. */
object Ice {
    val Day = Color(0xFFDCEBF4)
    val DayInk = Color(0xFF15304A)
    val Night = Color(0xFF0C1C2E)
    val NightInk = Color(0xFFF3F9FD)
    val Glow = Color(0xFFA8E4F2)

    /** Quiet text on [Night]. */
    val NightMuted = Color(0xFFB4CBDB)
}

val LightColors: ColorScheme = lightColorScheme(
    primary = Color(0xFF176C89),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFBFE3EF),
    onPrimaryContainer = Color(0xFF0E3A50),
    secondary = Color(0xFF176C89),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFBFE3EF),
    onSecondaryContainer = Color(0xFF0E3A50),
    tertiary = Color(0xFF176C89),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFBFE3EF),
    onTertiaryContainer = Color(0xFF0E3A50),
    background = Ice.Day,
    onBackground = Ice.DayInk,
    surface = Ice.Day,
    onSurface = Ice.DayInk,
    surfaceVariant = Color(0xFFC6DAE7),
    onSurfaceVariant = Color(0xFF49637A),
    surfaceTint = Color.Transparent,
    surfaceBright = Color.White,
    surfaceDim = Color(0xFFC6DAE7),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF1F8FC),
    surfaceContainer = Color(0xFFE7F2F8),
    surfaceContainerHigh = Color(0xFFD5E6F0),
    surfaceContainerHighest = Color(0xFFC6DAE7),
    inverseSurface = Color(0xFF17354F),
    inverseOnSurface = Color(0xFFF1F8FC),
    inversePrimary = Ice.Glow,
    outline = Color(0xFF7C95A9),
    outlineVariant = Color(0xFFB4CCDB),
    error = Color(0xFFA5303F),
    onError = Color.White,
    errorContainer = Color(0xFFF6D9DD),
    onErrorContainer = Color(0xFF6B1826),
    scrim = Ice.Night,
)

val NightColors: ColorScheme = darkColorScheme(
    primary = Ice.Glow,
    onPrimary = Color(0xFF10283D),
    primaryContainer = Color(0xFF1F4E69),
    onPrimaryContainer = Color(0xFFDDF4FB),
    secondary = Ice.Glow,
    onSecondary = Color(0xFF10283D),
    secondaryContainer = Color(0xFF1F4E69),
    onSecondaryContainer = Color(0xFFDDF4FB),
    tertiary = Ice.Glow,
    onTertiary = Color(0xFF10283D),
    tertiaryContainer = Color(0xFF1F4E69),
    onTertiaryContainer = Color(0xFFDDF4FB),
    background = Ice.Night,
    onBackground = Ice.NightInk,
    surface = Ice.Night,
    onSurface = Ice.NightInk,
    surfaceVariant = Color(0xFF24445F),
    onSurfaceVariant = Ice.NightMuted,
    surfaceTint = Color.Transparent,
    surfaceBright = Color(0xFF2E526F),
    surfaceDim = Color(0xFF081523),
    surfaceContainerLowest = Color(0xFF081523),
    surfaceContainerLow = Color(0xFF15304A),
    surfaceContainer = Color(0xFF193751),
    surfaceContainerHigh = Color(0xFF24445F),
    surfaceContainerHighest = Color(0xFF2E526F),
    inverseSurface = Color(0xFFE6F3FA),
    inverseOnSurface = Ice.DayInk,
    inversePrimary = Color(0xFF176C89),
    outline = Color(0xFF7393AB),
    outlineVariant = Color(0xFF335570),
    error = Color(0xFFFFB3BC),
    onError = Color(0xFF561420),
    errorContainer = Color(0xFF7A2936),
    onErrorContainer = Color(0xFFFFDADF),
    scrim = Color.Black,
)

/** Whether these are the night colours. */
val ColorScheme.isNight: Boolean get() = background != Ice.Day

private val RivoShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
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
