package com.krama.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * KRAMA — warm cream and sage identity.
 *
 * One editorial system across the sequence list, builder, player and settings:
 * a warm paper canvas, sage as the living/progress colour, terracotta for endings,
 * lavender reserved for repeat/loops, and a serif voice for headings and time.
 */
object Palette {
    // Surfaces — warm paper, never pure white.
    val Cream = Color(0xFFF8F3EA)
    val CreamDeep = Color(0xFFF1E9DB)
    val Paper = Color(0xFFFFFDF8)
    val PaperSunken = Color(0xFFF3EBDD)

    // Sage — growth, progress, primary action.
    val Sage = Color(0xFF6F8F6A)
    val SageDeep = Color(0xFF4C6749)
    val SageInk = Color(0xFF2B3A29)
    val SageMist = Color(0xFFE2EBDD)
    val SageMistDeep = Color(0xFFD2DFCB)

    // Terracotta — endings, warm accents.
    val Terracotta = Color(0xFFC07C5B)
    val TerracottaDeep = Color(0xFF965739)
    val TerracottaMist = Color(0xFFF5E4D7)

    // Lavender — repeat groups and loops.
    val Lavender = Color(0xFF9A8CC0)
    val LavenderDeep = Color(0xFF6A5B92)
    val LavenderMist = Color(0xFFECE7F4)

    // Ink — text and hairlines.
    val Ink = Color(0xFF2E2A24)
    val InkSoft = Color(0xFF6C665B)
    val InkFaint = Color(0xFF978E7F)
    val Line = Color(0xFFE4DBCB)
    val LineStrong = Color(0xFFD3C6B2)

    val Rose = Color(0xFFB2544C)
    val RoseMist = Color(0xFFF5E0DC)
    val Gold = Color(0xFFC79A4B)

    // Night.
    val Night = Color(0xFF161512)
    val NightCard = Color(0xFF211F1A)
    val NightRaised = Color(0xFF2B2721)
    val NightLine = Color(0xFF3C382F)
}

/** Tokens Material doesn't model directly: per-control accents, canvas and hairlines. */
@Immutable
data class KramaColors(
    val sage: Color, val sageMist: Color,
    val lavender: Color, val lavenderMist: Color,
    val terracotta: Color, val terracottaMist: Color,
    val grey: Color, val greyMist: Color,
    val rose: Color, val roseMist: Color,
    val card: Color, val workspace: Color,
    val canvas: Color, val line: Color, val ink: Color, val inkSoft: Color,
    val gold: Color,
)

private val LightKrama = KramaColors(
    sage = Palette.SageDeep, sageMist = Palette.SageMist,
    lavender = Palette.LavenderDeep, lavenderMist = Palette.LavenderMist,
    terracotta = Palette.TerracottaDeep, terracottaMist = Palette.TerracottaMist,
    grey = Palette.InkSoft, greyMist = Palette.CreamDeep,
    rose = Palette.Rose, roseMist = Palette.RoseMist,
    card = Palette.Paper, workspace = Palette.PaperSunken,
    canvas = Palette.Cream, line = Palette.Line,
    ink = Palette.Ink, inkSoft = Palette.InkSoft,
    gold = Palette.Gold,
)

private val DarkKrama = KramaColors(
    sage = Color(0xFFA9C2A4), sageMist = Color(0xFF2C3829),
    lavender = Color(0xFFC3B6E3), lavenderMist = Color(0xFF332E44),
    terracotta = Color(0xFFE2A487), terracottaMist = Color(0xFF412D24),
    grey = Color(0xFFBDB8AE), greyMist = Color(0xFF302D27),
    rose = Color(0xFFE29A92), roseMist = Color(0xFF402C29),
    card = Palette.NightCard, workspace = Color(0xFF1C1A16),
    canvas = Palette.Night, line = Palette.NightLine,
    ink = Color(0xFFECE5D8), inkSoft = Color(0xFFB7AFA2),
    gold = Color(0xFFD9B36B),
)

val LocalKramaColors = staticCompositionLocalOf { LightKrama }

object Krama {
    val colors: KramaColors
        @Composable get() = LocalKramaColors.current
}

/** Shared spacing scale — every screen uses these steps instead of ad-hoc values. */
object Space {
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 20.dp
    val xl = 28.dp
    val xxl = 36.dp
    val gutter = 20.dp
}

/** Shared corner radii. */
object Radii {
    val small = RoundedCornerShape(12.dp)
    val medium = RoundedCornerShape(18.dp)
    val large = RoundedCornerShape(24.dp)
    val xlarge = RoundedCornerShape(30.dp)
    val pill = RoundedCornerShape(50)
}

private val LightScheme = lightColorScheme(
    primary = Palette.SageDeep, onPrimary = Color.White,
    primaryContainer = Palette.SageMist, onPrimaryContainer = Palette.SageInk,
    secondary = Palette.LavenderDeep, onSecondary = Color.White,
    secondaryContainer = Palette.LavenderMist, onSecondaryContainer = Color(0xFF2C2545),
    tertiary = Palette.TerracottaDeep, onTertiary = Color.White,
    tertiaryContainer = Palette.TerracottaMist, onTertiaryContainer = Color(0xFF3E2214),
    background = Palette.Cream, onBackground = Palette.Ink,
    surface = Palette.Cream, onSurface = Palette.Ink,
    surfaceVariant = Palette.PaperSunken, onSurfaceVariant = Palette.InkSoft,
    surfaceContainerLowest = Palette.Paper,
    surfaceContainerLow = Color(0xFFFCF8F1),
    surfaceContainer = Palette.PaperSunken,
    surfaceContainerHigh = Color(0xFFEDE4D5),
    surfaceContainerHighest = Color(0xFFE6DCCB),
    outline = Palette.LineStrong, outlineVariant = Palette.Line,
    error = Palette.Rose,
)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFFA9C2A4), onPrimary = Color(0xFF1E2B1C),
    primaryContainer = Color(0xFF3A4A37), onPrimaryContainer = Color(0xFFDDE8D9),
    secondary = Color(0xFFC3B6E3), onSecondary = Color(0xFF2B2440),
    secondaryContainer = Color(0xFF433B5A), onSecondaryContainer = Color(0xFFE9E3F7),
    tertiary = Color(0xFFE2A487), onTertiary = Color(0xFF3E2214),
    tertiaryContainer = Color(0xFF5A3B2C), onTertiaryContainer = Color(0xFFF8E2D6),
    background = Palette.Night, onBackground = Color(0xFFECE6DA),
    surface = Palette.Night, onSurface = Color(0xFFECE6DA),
    surfaceVariant = Palette.NightRaised, onSurfaceVariant = Color(0xFFC4BDB0),
    surfaceContainerLowest = Color(0xFF100F0D),
    surfaceContainerLow = Palette.NightCard,
    surfaceContainer = Palette.NightCard,
    surfaceContainerHigh = Palette.NightRaised,
    surfaceContainerHighest = Color(0xFF3A3832),
    outline = Color(0xFF5A5650), outlineVariant = Palette.NightLine,
    error = Color(0xFFE29A92),
)

private val Display = FontFamily.Serif
private val Body = FontFamily.SansSerif

private val KramaTypography = Typography(
    displayLarge = TextStyle(fontFamily = Display, fontWeight = FontWeight.Medium, fontSize = 54.sp, lineHeight = 60.sp, letterSpacing = (-0.5).sp),
    displayMedium = TextStyle(fontFamily = Display, fontWeight = FontWeight.Medium, fontSize = 44.sp, lineHeight = 50.sp),
    displaySmall = TextStyle(fontFamily = Display, fontWeight = FontWeight.Medium, fontSize = 34.sp, lineHeight = 40.sp),
    headlineLarge = TextStyle(fontFamily = Display, fontWeight = FontWeight.Medium, fontSize = 30.sp, lineHeight = 36.sp),
    headlineMedium = TextStyle(fontFamily = Display, fontWeight = FontWeight.Medium, fontSize = 26.sp, lineHeight = 32.sp),
    headlineSmall = TextStyle(fontFamily = Display, fontWeight = FontWeight.Medium, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = Display, fontWeight = FontWeight.Medium, fontSize = 21.sp, lineHeight = 27.sp),
    titleMedium = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = 0.1.sp),
    titleSmall = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp),
    bodyLarge = TextStyle(fontFamily = Body, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.15.sp),
    bodyMedium = TextStyle(fontFamily = Body, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 21.sp, letterSpacing = 0.15.sp),
    bodySmall = TextStyle(fontFamily = Body, fontWeight = FontWeight.Normal, fontSize = 12.5.sp, lineHeight = 18.sp, letterSpacing = 0.2.sp),
    labelLarge = TextStyle(fontFamily = Body, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 18.sp, letterSpacing = 0.3.sp),
    labelMedium = TextStyle(fontFamily = Body, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.6.sp),
    labelSmall = TextStyle(fontFamily = Body, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.8.sp),
)

/** Large serif numerals for the player's time display, with tabular figures where available. */
val TimerTextStyle = TextStyle(
    fontFamily = Display,
    fontWeight = FontWeight.Light,
    fontSize = 66.sp,
    lineHeight = 72.sp,
    letterSpacing = 2.sp,
    fontFeatureSettings = "tnum",
)

/** Wordmark style — tracked, serif, the KRAMA signature. */
val WordmarkStyle = TextStyle(
    fontFamily = Display,
    fontWeight = FontWeight.Medium,
    fontSize = 24.sp,
    lineHeight = 28.sp,
    letterSpacing = 6.sp,
)

private val KramaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

@Composable
fun KramaTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalKramaColors provides if (darkTheme) DarkKrama else LightKrama) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkScheme else LightScheme,
            typography = KramaTypography,
            shapes = KramaShapes,
            content = content,
        )
    }
}
