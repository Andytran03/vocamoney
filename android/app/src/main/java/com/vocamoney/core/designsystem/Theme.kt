package com.vocamoney.core.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vocamoney.R

/**
 * Colour tokens from the Figma file "VocaMoney — App UI & Flows" (variables "VocaMoney Colors").
 * The product owner chose this dark neon-green glass style over the teal palette in PRD §5.
 */
object VocaColors {
    val BrandGreen = Color(0xFF2BEA7A)
    val OnGreen = Color(0xFF06130B)
    val GreenDeep = Color(0xFF0D3B22)
    val BgBase = Color(0xFF070908)

    /** Glass surfaces: white at 6%, 9% and 13%. */
    val Surface = Color(0x0FFFFFFF)
    val Surface2 = Color(0x17FFFFFF)
    val Surface3 = Color(0x21FFFFFF)
    val BorderSubtle = Color(0x24FFFFFF)

    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFA3ACA7)
    val TextMuted = Color(0xFF6E7772)

    val Pending = Color(0xFFF6BC61)
    val PendingTint = Color(0x1FF6BC61)
    val GreenTint = Color(0x242BEA7A)
    val Danger = Color(0xFFFF6F61)

    /** Hero header gradient (top to bottom). */
    val HeroTop = Color(0xFF12773F)
    val HeroMid = Color(0xFF0B3D22)

    /** Floating bottom bar fill. */
    val BarFill = Color(0xB8161A18)
}

/** 8dp spacing system (PRD §5). */
object Spacing {
    val xs = 4.dp
    val s = 8.dp
    val m = 16.dp
    val l = 24.dp
    val xl = 32.dp

    /** Screen side gutter used across the Figma screens. */
    val gutter = 18.dp
}

/** Plus Jakarta Sans, bundled (OFL, see third_party/plus-jakarta-sans). Covers Vietnamese. */
val PlusJakartaSans = FontFamily(
    Font(R.font.plus_jakarta_sans_regular, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans_medium, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans_semibold, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans_bold, FontWeight.Bold),
    Font(R.font.plus_jakarta_sans_extrabold, FontWeight.ExtraBold),
)

/** Text styles that Material's scale has no slot for. */
object VocaType {
    /** Figma "Amount/XL": big money figures. */
    val AmountXl = TextStyle(
        fontFamily = PlusJakartaSans,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 40.sp,
        lineHeight = 48.sp,
        letterSpacing = (-1.5).sp,
    )

    /** Small uppercase section label (Figma section headers such as "QUYỀN"). */
    val Overline = TextStyle(
        fontFamily = PlusJakartaSans,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.9.sp,
    )
}

private val VocaDarkColors = darkColorScheme(
    primary = VocaColors.BrandGreen,
    onPrimary = VocaColors.OnGreen,
    primaryContainer = VocaColors.GreenDeep,
    onPrimaryContainer = VocaColors.BrandGreen,
    secondary = VocaColors.TextPrimary,
    onSecondary = VocaColors.BgBase,
    tertiary = VocaColors.Pending,
    onTertiary = Color(0xFF211500),
    background = VocaColors.BgBase,
    onBackground = VocaColors.TextPrimary,
    surface = VocaColors.BgBase,
    onSurface = VocaColors.TextPrimary,
    surfaceVariant = Color(0xFF161A18),
    onSurfaceVariant = VocaColors.TextSecondary,
    surfaceContainer = Color(0xFF111513),
    outline = VocaColors.BorderSubtle,
    outlineVariant = Color(0x14FFFFFF),
    error = VocaColors.Danger,
    onError = VocaColors.BgBase,
)

private fun TextStyle.jakarta(): TextStyle = copy(fontFamily = PlusJakartaSans)

private val base = Typography()

// Sizes follow the Figma text styles: Heading/H2 18/26, Body 15/22, Caption 13/18, Label/Small 12/16, Label/Button 15/20.
private val VocaTypography = Typography(
    displayLarge = base.displayLarge.jakarta(),
    displayMedium = base.displayMedium.jakarta(),
    displaySmall = base.displaySmall.jakarta(),
    headlineLarge = base.headlineLarge.jakarta(),
    headlineMedium = base.headlineMedium.jakarta().copy(fontWeight = FontWeight.Bold),
    headlineSmall = TextStyle(fontFamily = PlusJakartaSans, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 32.sp, letterSpacing = (-0.4).sp),
    titleLarge = TextStyle(fontFamily = PlusJakartaSans, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = PlusJakartaSans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = PlusJakartaSans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
    bodyLarge = TextStyle(fontFamily = PlusJakartaSans, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = PlusJakartaSans, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
    bodySmall = TextStyle(fontFamily = PlusJakartaSans, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = PlusJakartaSans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = PlusJakartaSans, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = PlusJakartaSans, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
)

// Figma cards use radii 20–32dp; buttons and chips are full pills.
private val VocaShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

/** The app is dark-only by design (Figma style); there is no light variant. */
@Composable
fun VocaMoneyTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = VocaDarkColors, typography = VocaTypography, shapes = VocaShapes, content = content)
}
