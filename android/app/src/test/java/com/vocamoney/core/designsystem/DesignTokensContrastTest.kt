package com.vocamoney.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

/** The app palette must keep text readable: WCAG AA needs 4.5:1 for body text. */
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
    fun mutedTextOnSurface() = assertAA("text/muted on surface", VocaColors.TextMuted, VocaColors.Surface)

    @Test
    fun labelOnLime() = assertAA("on-lime on lime", VocaColors.OnLime, VocaColors.Lime)

    @Test
    fun limeOnBackground() = assertAA("lime on bg/base", VocaColors.Lime, VocaColors.BgBase)

    @Test
    fun limeOnSurface() = assertAA("lime on surface", VocaColors.Lime, VocaColors.Surface)

    @Test
    fun labelOnCoral() = assertAA("on-coral on coral", VocaColors.OnCoral, VocaColors.Coral)

    @Test
    fun coralOnBackground() = assertAA("coral on bg/base", VocaColors.Coral, VocaColors.BgBase)

    @Test
    fun textOnPaper() = assertAA("on-paper on paper", VocaColors.OnPaper, VocaColors.Paper)

    /** Opaque blend of [fg] at [alpha] over [bg], in sRGB, as the screen shows it. */
    private fun blend(fg: Color, bg: Color, alpha: Float) = Color(
        red = fg.red * alpha + bg.red * (1 - alpha),
        green = fg.green * alpha + bg.green * (1 - alpha),
        blue = fg.blue * alpha + bg.blue * (1 - alpha),
    )

    @Test
    fun dimmedLabelOnLime() = assertAA("on-lime at 72 percent on lime", blend(VocaColors.OnLime, VocaColors.Lime, 0.72f), VocaColors.Lime)

    @Test
    fun textOnEveryCardTone() = CardTone.entries.forEach { assertAA("text on ${it.name} card", it.content, it.container) }

    @Test
    fun dimmedTextOnLightTones() = listOf(CardTone.Lavender, CardTone.Sky, CardTone.Mint, CardTone.Peach).forEach {
        assertAA("dimmed text on ${it.name} card", blend(it.content, it.container, 0.72f), it.container)
    }
}
