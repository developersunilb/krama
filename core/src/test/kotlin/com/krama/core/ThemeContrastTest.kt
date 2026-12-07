package com.krama.core

import com.krama.core.design.Contrast
import com.krama.core.design.Tokens
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeContrastTest {
    private fun check(label: String, t: Tokens) {
        val bad = t.pairs().filter { Contrast.ratio(it.background, it.foreground) < 4.5 }
            .map { "${it.name}: ${"%.2f".format(Contrast.ratio(it.background, it.foreground))}" }
        assertTrue("$label pairings below 4.5:1 -> $bad", bad.isEmpty())
    }
    @Test fun lightPairsMeetAA() = check("light", Tokens.Light)
    @Test fun darkPairsMeetAA() = check("dark", Tokens.Dark)
}
