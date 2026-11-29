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

// Calm palette: warm ivory, sage, muted lavender, soft terracotta, gentle grey.
object Palette {
    val Ivory = Color(0xFFFAF6EE)
    val IvoryDeep = Color(0xFFF2ECDF)
    val Paper = Color(0xFFFFFDF8)
    val Sage = Color(0xFF8FA98B)
    val SageDeep = Color(0xFF5E7A5A)
    val SageMist = Color(0xFFE3EBDF)
    val Lavender = Color(0xFFA99BC9)
    val LavenderDeep = Color(0xFF6E5F95)
    val LavenderMist = Color(0xFFECE7F5)
    val Terracotta = Color(0xFFC98A6B)
    val TerracottaDeep = Color(0xFF9C5F43)
    val TerracottaMist = Color(0xFFF6E6DC)
    val Grey = Color(0xFF8C8A86)
    val Ink = Color(0xFF34322E)
    val InkSoft = Color(0xFF66625B)
    val Rose = Color(0xFFB4615A)

    val Night = Color(0xFF1C1B19)
    val NightCard = Color(0xFF26251F)
    val NightRaised = Color(0xFF302E28)
}

/** Extra tokens Material doesn't model: per-control accent colours. */
@Immutable
data class KramaColors(
    val sage: Color, val sageMist: Color,
    val lavender: Color, val lavenderMist: Color,
    val terracotta: Color, val terracottaMist: Color,
    val grey: Color, val greyMist: Color,
    val rose: Color, val roseMist: Color,
    val card: Color, val workspace: Color,
)

private val LightKrama = KramaColors(
    sage = Palette.SageDeep, sageMist = Palette.SageMist,
    lavender = Palette.LavenderDeep, lavenderMist = Palette.LavenderMist,
    terracotta = Palette.TerracottaDeep, terracottaMist = Palette.TerracottaMist,
    grey = Palette.InkSoft, greyMist = Color(0xFFECE9E3),
    rose = Palette.Rose, roseMist = Color(0xFFF5E1DE),
    card = Palette.Paper, workspace = Palette.IvoryDeep,
)

private val DarkKrama = KramaColors(
    sage = Color(0xFFA9C2A4), sageMist = Color(0xFF2F3A2D),
    lavender = Color(0xFFC3B6E3), lavenderMist = Color(0xFF353046),
    terracotta = Color(0xFFE2A487), terracottaMist = Color(0xFF443129),
    grey = Color(0xFFBDB8AE), greyMist = Color(0xFF34322D),
    rose = Color(0xFFE29A92), roseMist = Color(0xFF45302D),
    card = Palette.NightCard, workspace = Color(0xFF22211D),
)

val LocalKramaColors = staticCompositionLocalOf { LightKrama }

object Krama {
    val colors: KramaColors
        @Composable get() = LocalKramaColors.current
}

private val LightScheme = lightColorScheme(
    primary = Palette.SageDeep, onPrimary = Color.White,
    primaryContainer = Palette.SageMist, onPrimaryContainer = Color(0xFF263524),
    secondary = Palette.LavenderDeep, onSecondary = Color.White,
    secondaryContainer = Palette.LavenderMist, onSecondaryContainer = Color(0xFF2E2547),
    tertiary = Palette.TerracottaDeep, onTertiary = Color.White,
    tertiaryContainer = Palette.TerracottaMist, onTertiaryContainer = Color(0xFF3E2214),
    background = Palette.Ivory, onBackground = Palette.Ink,
    surface = Palette.Ivory, onSurface = Palette.Ink,
    surfaceVariant = Palette.IvoryDeep, onSurfaceVariant = Palette.InkSoft,
    surfaceContainerLowest = Palette.Paper,
    surfaceContainerLow = Color(0xFFF7F2E8),
    surfaceContainer = Palette.IvoryDeep,
    surfaceContainerHigh = Color(0xFFEDE6D7),
    surfaceContainerHighest = Color(0xFFE7DFCF),
    outline = Color(0xFFCFC7B8), outlineVariant = Color(0xFFE3DCCF),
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
    surfaceContainerLowest = Color(0xFF161513),
    surfaceContainerLow = Palette.NightCard,
    surfaceContainer = Palette.NightCard,
    surfaceContainerHigh = Palette.NightRaised,
    surfaceContainerHighest = Color(0xFF3A3832),
    outline = Color(0xFF5A5650), outlineVariant = Color(0xFF3F3C36),
    error = Color(0xFFE29A92),
)

private val Display = FontFamily.Serif

private val KramaTypography = Typography().let { t ->
    t.copy(
        displaySmall = t.displaySmall.copy(fontFamily = Display, fontWeight = FontWeight.Medium),
        headlineLarge = t.headlineLarge.copy(fontFamily = Display, fontWeight = FontWeight.Medium),
        headlineMedium = t.headlineMedium.copy(fontFamily = Display, fontWeight = FontWeight.Medium),
        headlineSmall = t.headlineSmall.copy(fontFamily = Display, fontWeight = FontWeight.Medium),
        titleLarge = t.titleLarge.copy(fontFamily = Display, fontWeight = FontWeight.Medium),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    )
}

/** Large tabular numerals for the player's time display. */
val TimerTextStyle = TextStyle(
    fontFamily = FontFamily.Serif,
    fontWeight = FontWeight.Light,
    fontSize = 64.sp,
    letterSpacing = 1.sp,
)

private val KramaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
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
