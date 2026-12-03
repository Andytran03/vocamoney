package com.vocamoney.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val GlassShape: Shape = RoundedCornerShape(22.dp)

/** Thin light edge that fades downwards, like the Figma glass cards. */
private val GlassEdge = Brush.verticalGradient(listOf(Color(0x33FFFFFF), Color(0x0DFFFFFF)))

/**
 * Glass surface: translucent white fill and a fine gradient edge.
 * Compose cannot blur what lies behind a view, so the Figma background blur is approximated by the fill.
 */
fun Modifier.glass(shape: Shape = GlassShape): Modifier = this
    .clip(shape)
    .background(VocaColors.Surface, shape)
    .border(1.dp, GlassEdge, shape)

/** Near-black screen with the two soft green glows ("Glow/Top", "Glow/Bottom") from every Figma screen. */
@Composable
fun GlowBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(VocaColors.BgBase)
            .drawBehind {
                val topCenter = Offset(size.width * 0.1f, -size.height * 0.03f)
                val topRadius = size.width * 0.95f
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(VocaColors.BrandGreen.copy(alpha = 0.20f), Color.Transparent),
                        center = topCenter,
                        radius = topRadius,
                    ),
                    radius = topRadius,
                    center = topCenter,
                )
                val bottomCenter = Offset(size.width * 1.05f, size.height * 0.88f)
                val bottomRadius = size.width * 0.8f
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(VocaColors.BrandGreen.copy(alpha = 0.09f), Color.Transparent),
                        center = bottomCenter,
                        radius = bottomRadius,
                    ),
                    radius = bottomRadius,
                    center = bottomCenter,
                )
            },
        content = content,
    )
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(Spacing.m),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .glass()
            .padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
        content = content,
    )
}

/** Green glass header that runs up under the status bar, rounded at the bottom (S04, S07). */
@Composable
fun HeroHeader(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    0f to VocaColors.HeroTop,
                    0.45f to VocaColors.HeroMid,
                    1f to Color(0x0AFFFFFF),
                ),
            )
            .border(1.dp, Brush.verticalGradient(listOf(Color.Transparent, Color(0x1FFFFFFF))), shape)
            .statusBarsPadding()
            .padding(horizontal = Spacing.gutter, vertical = Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
        content = content,
    )
}

/** Primary action: neon green pill. */
@Composable
fun NeonButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 50.dp),
        enabled = enabled,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = VocaColors.BrandGreen,
            contentColor = VocaColors.OnGreen,
            disabledContainerColor = Color(0xFF1D4A31),
            disabledContentColor = Color(0x73FFFFFF),
        ),
        contentPadding = PaddingValues(horizontal = 22.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

enum class PillTone { Success, Pending, Neutral }

/** Small status chip with a leading dot ("Đã ghi nhận", "Bản nháp"). */
@Composable
fun StatusPill(text: String, tone: PillTone, modifier: Modifier = Modifier) {
    val (fg, bg) = when (tone) {
        PillTone.Success -> VocaColors.BrandGreen to VocaColors.GreenTint
        PillTone.Pending -> VocaColors.Pending to VocaColors.PendingTint
        PillTone.Neutral -> VocaColors.TextSecondary to VocaColors.Surface2
    }
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.25f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (tone != PillTone.Neutral) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(fg))
        }
        Text(text, style = MaterialTheme.typography.labelMedium, color = fg)
    }
}

/** Round duotone icon in a glass ring, used for category and settings icons. */
@Composable
fun IconBadge(
    glyph: DuoGlyph,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    color: Color = VocaColors.TextPrimary,
    accent: Color = VocaColors.BrandGreen,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(VocaColors.Surface2)
            .border(1.dp, VocaColors.BorderSubtle, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        DuoIcon(glyph, contentDescription = null, color = color, accent = accent, modifier = Modifier.size(size * 0.5f))
    }
}

/**
 * Big neon mic (S05). Two faint rings sit around it. When [enabled] is false it turns grey,
 * so the screen never pretends to record before the ASR slice ships.
 */
@Composable
fun MicButton(
    glyph: DuoGlyph,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fill = if (enabled) VocaColors.BrandGreen else VocaColors.Surface2
    val tint = if (enabled) VocaColors.OnGreen else VocaColors.TextMuted
    val ring = if (enabled) VocaColors.BrandGreen else Color.White
    Box(
        modifier = modifier
            .size(168.dp)
            .drawBehind {
                drawCircle(ring.copy(alpha = 0.04f), radius = size.minDimension / 2f)
                drawCircle(ring.copy(alpha = 0.08f), radius = size.minDimension / 2f - 16.dp.toPx())
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(104.dp)
                .clip(CircleShape)
                .background(fill)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics { this.contentDescription = contentDescription },
            contentAlignment = Alignment.Center,
        ) {
            // On neon green both tones go dark, so the fill reads as a soft shade of the outline.
            DuoIcon(glyph, contentDescription = null, color = tint, accent = tint, modifier = Modifier.size(44.dp))
        }
    }
}

/** Empty state: a glowing halo with an icon in the middle (S08b). */
@Composable
fun EmptyHalo(glyph: DuoGlyph, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(128.dp)
            .background(
                Brush.radialGradient(listOf(VocaColors.BrandGreen.copy(alpha = 0.2f), Color.Transparent)),
                CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        IconBadge(glyph, size = 72.dp)
    }
}

/** Small uppercase label above a group of rows. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        style = VocaType.Overline,
        color = VocaColors.TextMuted,
        modifier = modifier
            .padding(start = Spacing.xs, top = Spacing.l, bottom = Spacing.s)
            .semantics { heading() },
    )
}

/** One row in a glass list (S10): icon, title, subtitle and an optional trailing slot. */
@Composable
fun ListRow(
    glyph: DuoGlyph,
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    titleColor: Color = VocaColors.TextPrimary,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(horizontal = 14.dp, vertical = 11.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(glyph)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = titleColor)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = VocaColors.TextSecondary)
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(Spacing.s))
            trailing()
        }
    }
}
