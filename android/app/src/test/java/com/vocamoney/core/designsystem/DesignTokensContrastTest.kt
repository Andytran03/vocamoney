package com.vocamoney.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Figma palette must keep text readable: WCAG AA needs 4.5:1 for body text. */
class DesignTokensContrastTest {

    private fun contrast(a: Color, b: Color): Double {
        val la = a.luminance().toDouble()
        val lb = b.luminance().toDouble()
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private fun assertAA(name: String, fg: Color, bg: Color) {
        val ratio = contrast(fg, bg)
        assertTrue("$name contrast is %.2f:1, needs 4.5:1".format(ratio), ratio >= 4.5)
    }

    @Test
    fun primaryTextOnBackground() = assertAA("text/primary on bg/base", VocaColors.TextPrimary, VocaColors.BgBase)

    @Test
    fun secondaryTextOnBackground() = assertAA("text/secondary on bg/base", VocaColors.TextSecondary, VocaColors.BgBase)

    @Test
    fun buttonLabelOnGreen() = assertAA("on-green on brand/green", VocaColors.OnGreen, VocaColors.BrandGreen)

    @Test
    fun greenOnBackground() = assertAA("brand/green on bg/base", VocaColors.BrandGreen, VocaColors.BgBase)

    @Test
    fun pendingOnBackground() = assertAA("status/pending on bg/base", VocaColors.Pending, VocaColors.BgBase)

    @Test
    fun whiteOnHeroGradientTop() = assertAA("white on hero top", VocaColors.TextPrimary, VocaColors.HeroTop)
}
