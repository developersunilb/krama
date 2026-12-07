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
import com.krama.core.design.Tokens

// Calm palette: warm ivory, sage, muted lavender, soft terracotta, gentle grey.
object Palette {
    val Ivory = Color(0xFFFAF6EE)
    val IvoryDeep = Color(0xFFF2ECDF)
    val Paper = Color(0xFFFFFDF8)
    val Sage = Color(0xFF8FA98B)
    val SageDeep = Color(0xFF4F6B4B)
    val SageMist = Color(0xFFE3EBDF)
    val Lavender = Color(0xFFA99BC9)
    val LavenderDeep = Color(0xFF6E5F95)
    val LavenderMist = Color(0xFFECE7F5)
    val Terracotta = Color(0xFFC98A6B)
    val TerracottaDeep = Color(0xFF8C5139)
    val TerracottaMist = Color(0xFFF6E6DC)
    val Grey = Color(0xFF8C8A86)
    val Ink = Color(0xFF34322E)
    val InkSoft = Color(0xFF66625B)
    val Rose = Color(0xFF9E4A44)

    val Night = Color(0xFF1C1B19)
    val NightCard = Color(0xFF26251F)
    val NightRaised = Color(0xFF302E28)
}

/** Extra tokens Material doesn't model: per-control accent colours. Values come from core [Tokens]. */
@Immutable
data class KramaColors(
    val sage: Color, val sageMist: Color,
    val lavender: Color, val lavenderMist: Color,
    val terracotta: Color, val terracottaMist: Color,
    val grey: Color, val greyMist: Color,
    val rose: Color, val roseMist: Color,
    val card: Color, val workspace: Color,
    /** Text/icon colour for content sitting on a solid accent fill. */
    val onAccent: Color,
)

private fun Tokens.toKrama() = KramaColors(
    sage = Color(sage), sageMist = Color(sageMist), lavender = Color(lavender), lavenderMist = Color(lavenderMist),
    terracotta = Color(terracotta), terracottaMist = Color(terracottaMist), grey = Color(grey), greyMist = Color(greyMist),
    rose = Color(rose), roseMist = Color(roseMist), card = Color(card), workspace = Color(workspace), onAccent = Color(onAccent),
)

private val LightKrama = Tokens.Light.toKrama()
private val DarkKrama = Tokens.Dark.toKrama()

val LocalKramaColors = staticCompositionLocalOf { LightKrama }

object Krama {
    val colors: KramaColors
        @Composable get() = LocalKramaColors.current
}

private val LightScheme = Tokens.Light.let { t ->
    lightColorScheme(
        primary = Color(t.primary), onPrimary = Color(t.onPrimary),
        primaryContainer = Color(t.primaryContainer), onPrimaryContainer = Color(t.onPrimaryContainer),
        secondary = Color(t.secondary), onSecondary = Color(t.onSecondary),
        secondaryContainer = Color(t.secondaryContainer), onSecondaryContainer = Color(t.onSecondaryContainer),
        tertiary = Color(t.tertiary), onTertiary = Color(t.onTertiary),
        tertiaryContainer = Color(t.tertiaryContainer), onTertiaryContainer = Color(t.onTertiaryContainer),
        background = Color(t.background), onBackground = Color(t.ink),
        surface = Color(t.background), onSurface = Color(t.ink),
        surfaceVariant = Color(t.surfaceVariant), onSurfaceVariant = Color(t.onSurfaceVariant),
        surfaceContainerLowest = Color(t.card),
        surfaceContainerLow = Color(0xFFF7F2E8),
        surfaceContainer = Color(t.workspace),
        surfaceContainerHigh = Color(t.chip),
        surfaceContainerHighest = Color(0xFFE7DFCF),
        outline = Color(0xFFCFC7B8), outlineVariant = Color(0xFFE3DCCF),
        error = Color(t.error), onError = Color(t.onError),
    )
}

private val DarkScheme = Tokens.Dark.let { t ->
    darkColorScheme(
        primary = Color(t.primary), onPrimary = Color(t.onPrimary),
        primaryContainer = Color(t.primaryContainer), onPrimaryContainer = Color(t.onPrimaryContainer),
        secondary = Color(t.secondary), onSecondary = Color(t.onSecondary),
        secondaryContainer = Color(t.secondaryContainer), onSecondaryContainer = Color(t.onSecondaryContainer),
        tertiary = Color(t.tertiary), onTertiary = Color(t.onTertiary),
        tertiaryContainer = Color(t.tertiaryContainer), onTertiaryContainer = Color(t.onTertiaryContainer),
        background = Color(t.background), onBackground = Color(t.ink),
        surface = Color(t.background), onSurface = Color(t.ink),
        surfaceVariant = Color(t.surfaceVariant), onSurfaceVariant = Color(t.onSurfaceVariant),
        surfaceContainerLowest = Color(0xFF161513),
        surfaceContainerLow = Color(t.card),
        surfaceContainer = Color(t.card),
        surfaceContainerHigh = Color(t.chip),
        surfaceContainerHighest = Color(0xFF3A3832),
        outline = Color(0xFF5A5650), outlineVariant = Color(0xFF3F3C36),
        error = Color(t.error), onError = Color(t.onError),
    )
}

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
