package com.pulsehrv.app.mobile

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/** Status colours used as text must reach WCAG 4.5:1 on cards, in dark and light themes. */
class PaletteContrastTest {
    private fun lum(c: Color): Double {
        fun ch(v: Float) = if (v <= 0.03928f) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        return 0.2126 * ch(c.red) + 0.7152 * ch(c.green) + 0.0722 * ch(c.blue)
    }
    private fun ratio(a: Color, b: Color): Double {
        val (hi, lo) = listOf(lum(a), lum(b)).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    @Test
    fun statusColoursReadOnCards() {
        for (dark in listOf(true, false)) {
            HealthColors.isDark = dark
            val card = HealthColors.cardBackground
            for ((name, c) in listOf("optimal" to HealthColors.optimal, "moderate" to HealthColors.moderate,
                "strained" to HealthColors.strained, "teal" to HealthColors.teal, "caption" to HealthColors.captionColor)) {
                val r = ratio(c, card)
                assertTrue("$name on card (dark=$dark) is ${"%.2f".format(r)}:1", r >= 4.5)
            }
        }
        HealthColors.isDark = true
    }
}
