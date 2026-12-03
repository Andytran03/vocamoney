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
 * Colour tokens. Palette from the product owner's reference image (2026-12-02): near-black screens,
 * lime-yellow hero cards, off-white cards and a coral accent, with large rounded corners.
 * It replaces the dark neon-green glass palette of the first Figma pass.
 */
object VocaColors {
    /** Primary accent: lime yellow. Text on it is always [OnLime]. */
    val Lime = Color(0xFFDDF26B)
    val OnLime = Color(0xFF14160A)
    /** Dark olive for disabled lime controls and the mic disc inside the lime hero. */
    val LimeDeep = Color(0xFF2E3412)
    val LimeTint = Color(0x24DDF26B)

    /** Secondary accent: coral, used for items that need attention (drafts, the bank inbox). */
    val Coral = Color(0xFFF47A5A)
    val OnCoral = Color(0xFF1C0E09)
    val CoralTint = Color(0x24F47A5A)

    /** Off-white card with dark text. */
    val Paper = Color(0xFFF5F5F0)
    val OnPaper = Color(0xFF121212)

    /** Extra card tones so info cards are easy to tell apart. Text on all of them is [OnTone]. */
    val Lavender = Color(0xFFC8B6FF)
    val Sky = Color(0xFF9ED3FF)
    val Mint = Color(0xFFA6E8C4)
    val Peach = Color(0xFFFFCB8E)
    val OnTone = Color(0xFF141414)

    val BgBase = Color(0xFF0D0D0D)

    /** Solid charcoal surfaces (the reference has no glass). */
    val Surface = Color(0xFF1A1A1A)
    val Surface2 = Color(0xFF242424)
    val Surface3 = Color(0xFF2E2E2E)
    val BorderSubtle = Color(0x17FFFFFF)

    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFA8A8A2)
    val TextMuted = Color(0xFF8A8A84)

    val Pending = Coral
    val PendingTint = CoralTint
    val Danger = Color(0xFFFF5A5F)

    /** Floating bottom bar fill. */
    val BarFill = Color(0xF21A1A1A)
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
    primary = VocaColors.Lime,
    onPrimary = VocaColors.OnLime,
    primaryContainer = VocaColors.LimeDeep,
    onPrimaryContainer = VocaColors.Lime,
    secondary = VocaColors.TextPrimary,
    onSecondary = VocaColors.BgBase,
    tertiary = VocaColors.Coral,
    onTertiary = VocaColors.OnCoral,
    background = VocaColors.BgBase,
    onBackground = VocaColors.TextPrimary,
    surface = VocaColors.BgBase,
    onSurface = VocaColors.TextPrimary,
    surfaceVariant = VocaColors.Surface2,
    onSurfaceVariant = VocaColors.TextSecondary,
    surfaceContainer = VocaColors.Surface,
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
