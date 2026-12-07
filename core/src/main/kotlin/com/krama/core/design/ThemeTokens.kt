package com.krama.core.design

import kotlin.math.pow

/**
 * KRAMA's colour tokens as plain ARGB values, shared by the Compose theme and by a JVM test that
 * checks every text-on-background pairing for WCAG AA contrast (4.5:1) in light and dark.
 * Add a pairing to [pairs] whenever a new container/text combination is used in the UI.
 */
class Tokens(
    // neutrals
    val background: Long, val workspace: Long, val card: Long, val chip: Long,
    val ink: Long, val inkSoft: Long,
    // accents (used as text/icon colour) and their tinted containers
    val sage: Long, val sageMist: Long, val lavender: Long, val lavenderMist: Long,
    val terracotta: Long, val terracottaMist: Long, val grey: Long, val greyMist: Long,
    val rose: Long, val roseMist: Long,
    /** Text/icon colour placed on a solid accent fill (count badge, play button). */
    val onAccent: Long,
    // Material roles
    val primary: Long, val onPrimary: Long, val primaryContainer: Long, val onPrimaryContainer: Long,
    val secondary: Long, val onSecondary: Long, val secondaryContainer: Long, val onSecondaryContainer: Long,
    val tertiary: Long, val onTertiary: Long, val tertiaryContainer: Long, val onTertiaryContainer: Long,
    val surfaceVariant: Long, val onSurfaceVariant: Long, val error: Long, val onError: Long,
) {
    data class Pairing(val name: String, val background: Long, val foreground: Long)

    fun pairs(): List<Pairing> = listOf(
        Pairing("ink on background", background, ink), Pairing("ink on workspace", workspace, ink),
        Pairing("ink on card", card, ink), Pairing("ink on chip", chip, ink),
        Pairing("inkSoft on background", background, inkSoft), Pairing("inkSoft on workspace", workspace, inkSoft),
        Pairing("inkSoft on card", card, inkSoft), Pairing("inkSoft on chip", chip, inkSoft),
        Pairing("onSurfaceVariant on surfaceVariant", surfaceVariant, onSurfaceVariant),
        Pairing("onSurfaceVariant on card", card, onSurfaceVariant),
        Pairing("onSurfaceVariant on background", background, onSurfaceVariant),
        Pairing("onSurfaceVariant on workspace", workspace, onSurfaceVariant),
        Pairing("onPrimary on primary", primary, onPrimary), Pairing("onPrimaryContainer on primaryContainer", primaryContainer, onPrimaryContainer),
        Pairing("onSecondary on secondary", secondary, onSecondary), Pairing("onSecondaryContainer on secondaryContainer", secondaryContainer, onSecondaryContainer),
        Pairing("onTertiary on tertiary", tertiary, onTertiary), Pairing("onTertiaryContainer on tertiaryContainer", tertiaryContainer, onTertiaryContainer),
        Pairing("error on card", card, error), Pairing("error on background", background, error), Pairing("onError on error", error, onError),
    ) + listOf("sage" to (sage to sageMist), "lavender" to (lavender to lavenderMist), "terracotta" to (terracotta to terracottaMist),
        "grey" to (grey to greyMist), "rose" to (rose to roseMist)).flatMap { (n, p) ->
        val (accent, mist) = p
        listOf(
            Pairing("$n on its mist", mist, accent), Pairing("$n on card", card, accent),
            Pairing("$n on background", background, accent), Pairing("$n on workspace", workspace, accent),
            Pairing("onAccent on $n", accent, onAccent), Pairing("ink on $n mist", mist, ink), Pairing("inkSoft on $n mist", mist, inkSoft),
        )
    }

    companion object {
        val Light = Tokens(
            background = 0xFFFAF6EE, workspace = 0xFFF2ECDF, card = 0xFFFFFDF8, chip = 0xFFEDE6D7,
            ink = 0xFF34322E, inkSoft = 0xFF66625B,
            sage = 0xFF4F6B4B, sageMist = 0xFFE3EBDF, lavender = 0xFF6E5F95, lavenderMist = 0xFFECE7F5,
            terracotta = 0xFF8C5139, terracottaMist = 0xFFF6E6DC, grey = 0xFF66625B, greyMist = 0xFFECE9E3,
            rose = 0xFF9E4A44, roseMist = 0xFFF5E1DE, onAccent = 0xFFFFFFFF,
            primary = 0xFF4F6B4B, onPrimary = 0xFFFFFFFF, primaryContainer = 0xFFE3EBDF, onPrimaryContainer = 0xFF263524,
            secondary = 0xFF6E5F95, onSecondary = 0xFFFFFFFF, secondaryContainer = 0xFFECE7F5, onSecondaryContainer = 0xFF2E2547,
            tertiary = 0xFF8C5139, onTertiary = 0xFFFFFFFF, tertiaryContainer = 0xFFF6E6DC, onTertiaryContainer = 0xFF3E2214,
            surfaceVariant = 0xFFF2ECDF, onSurfaceVariant = 0xFF66625B, error = 0xFF9E4A44, onError = 0xFFFFFFFF,
        )
        val Dark = Tokens(
            background = 0xFF1C1B19, workspace = 0xFF22211D, card = 0xFF26251F, chip = 0xFF302E28,
            ink = 0xFFECE6DA, inkSoft = 0xFFC4BDB0,
            sage = 0xFFA9C2A4, sageMist = 0xFF2F3A2D, lavender = 0xFFC3B6E3, lavenderMist = 0xFF353046,
            terracotta = 0xFFE2A487, terracottaMist = 0xFF443129, grey = 0xFFBDB8AE, greyMist = 0xFF34322D,
            rose = 0xFFE29A92, roseMist = 0xFF45302D, onAccent = 0xFF1C1B19,
            primary = 0xFFA9C2A4, onPrimary = 0xFF1E2B1C, primaryContainer = 0xFF3A4A37, onPrimaryContainer = 0xFFDDE8D9,
            secondary = 0xFFC3B6E3, onSecondary = 0xFF2B2440, secondaryContainer = 0xFF433B5A, onSecondaryContainer = 0xFFE9E3F7,
            tertiary = 0xFFE2A487, onTertiary = 0xFF3E2214, tertiaryContainer = 0xFF5A3B2C, onTertiaryContainer = 0xFFF8E2D6,
            surfaceVariant = 0xFF302E28, onSurfaceVariant = 0xFFC4BDB0, error = 0xFFE29A92, onError = 0xFF1C1B19,
        )
    }
}

object Contrast {
    private fun lin(c: Int): Double { val v = c / 255.0; return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4) }
    fun luminance(argb: Long): Double {
        val r = ((argb shr 16) and 0xFF).toInt(); val g = ((argb shr 8) and 0xFF).toInt(); val b = (argb and 0xFF).toInt()
        return 0.2126 * lin(r) + 0.7152 * lin(g) + 0.0722 * lin(b)
    }
    fun ratio(a: Long, b: Long): Double {
        val l1 = luminance(a); val l2 = luminance(b)
        return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }
}
