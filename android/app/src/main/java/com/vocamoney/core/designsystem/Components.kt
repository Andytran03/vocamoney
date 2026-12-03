package com.vocamoney.core.designsystem

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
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
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val GlassShape: Shape = RoundedCornerShape(24.dp)

/** Card surface: solid charcoal with a hairline edge. (Name kept from the glass pass; the palette is now flat.) */
fun Modifier.glass(shape: Shape = GlassShape): Modifier = this
    .clip(shape)
    .background(VocaColors.Surface, shape)
    .border(1.dp, VocaColors.BorderSubtle, shape)

/** Flat near-black screen background. */
@Composable
fun AppBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(VocaColors.BgBase),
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

/** Card fills. Each info card gets its own tone so they are easy to tell apart. */
enum class CardTone(val container: Color, val content: Color) {
    Charcoal(VocaColors.Surface, VocaColors.TextPrimary),
    Lime(VocaColors.Lime, VocaColors.OnLime),
    Coral(VocaColors.Coral, VocaColors.OnCoral),
    Lavender(VocaColors.Lavender, VocaColors.OnTone),
    Sky(VocaColors.Sky, VocaColors.OnTone),
    Mint(VocaColors.Mint, VocaColors.OnTone),
    Peach(VocaColors.Peach, VocaColors.OnTone),
    Paper(VocaColors.Paper, VocaColors.OnPaper),
}

/** Solid coloured card. Text inside defaults to the tone's content colour. */
@Composable
fun ToneCard(
    tone: CardTone,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(Spacing.m),
    content: @Composable ColumnScope.() -> Unit,
) {
    CompositionLocalProvider(LocalContentColor provides tone.content) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(GlassShape)
                .background(tone.container, GlassShape)
                .padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
            content = content,
        )
    }
}

/** A 3D colour icon (Fluent Emoji 3D, MIT, see third_party/fluentui-emoji). Decorative: no content description. */
@Composable
fun Icon3D(@DrawableRes icon: Int, modifier: Modifier = Modifier, size: Dp = 24.dp, enabled: Boolean = true) {
    Image(
        painter = painterResource(icon),
        contentDescription = null,
        modifier = modifier.size(size).alpha(if (enabled) 1f else 0.45f),
        colorFilter = if (enabled) null else ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }),
    )
}

/**
 * Lime header that runs up under the status bar, rounded at the bottom (S04, S07).
 * Content inside defaults to dark [VocaColors.OnLime] text.
 */
@Composable
fun HeroHeader(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp)
    CompositionLocalProvider(LocalContentColor provides VocaColors.OnLime) {
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(shape)
                .background(VocaColors.Lime)
                .statusBarsPadding()
                .padding(horizontal = Spacing.gutter, vertical = Spacing.m),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
            content = content,
        )
    }
}

/** Primary action: lime pill. */
@Composable
fun PillButton(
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
            containerColor = VocaColors.Lime,
            contentColor = VocaColors.OnLime,
            disabledContainerColor = VocaColors.LimeDeep,
            disabledContentColor = Color(0x73FFFFFF),
        ),
        contentPadding = PaddingValues(horizontal = 22.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

enum class PillTone {
    Success, Pending, Neutral,

    /** Dark pill for use on a lime or coral card. */
    OnAccent,
}

/** Small status chip with a leading dot ("Đã ghi nhận", "Bản nháp"). */
@Composable
fun StatusPill(text: String, tone: PillTone, modifier: Modifier = Modifier) {
    val (fg, bg) = when (tone) {
        PillTone.Success -> VocaColors.Lime to VocaColors.LimeTint
        PillTone.Pending -> VocaColors.Pending to VocaColors.PendingTint
        PillTone.Neutral -> VocaColors.TextSecondary to VocaColors.Surface2
        PillTone.OnAccent -> VocaColors.TextPrimary to VocaColors.OnLime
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
        if (tone == PillTone.Success || tone == PillTone.Pending) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(fg))
        }
        Text(text, style = MaterialTheme.typography.labelMedium, color = fg)
    }
}

/** 3D icon on a soft round plate that suits the card it sits on (category and settings icons). */
@Composable
fun IconBadge(@DrawableRes icon: Int, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    val plate = if (LocalContentColor.current == VocaColors.TextPrimary) VocaColors.Surface2 else Color.White.copy(alpha = 0.45f)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(plate),
        contentAlignment = Alignment.Center,
    ) {
        Icon3D(icon, size = size * 0.62f)
    }
}

/**
 * Big lime mic (S05). Two faint rings sit around it. When [enabled] is false it turns grey,
 * so the screen never pretends to record before the ASR slice ships.
 */
@Composable
fun MicButton(
    @DrawableRes icon: Int,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fill = if (enabled) VocaColors.Lime else VocaColors.Surface2
    val ring = if (enabled) VocaColors.Lime else Color.White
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
            Icon3D(icon, size = 52.dp, enabled = enabled)
        }
    }
}

/** Empty state: a soft lime halo with an icon in the middle (S08b). */
@Composable
fun EmptyHalo(@DrawableRes icon: Int, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(128.dp)
            .background(
                Brush.radialGradient(listOf(VocaColors.Lime.copy(alpha = 0.2f), Color.Transparent)),
                CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        IconBadge(icon, size = 72.dp)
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

/** One row in a card list (works on charcoal and on tone cards) (S10): icon, title, subtitle and an optional trailing slot. */
@Composable
fun ListRow(
    @DrawableRes icon: Int,
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    titleColor: Color = LocalContentColor.current,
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
        IconBadge(icon)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = titleColor)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (titleColor == VocaColors.TextPrimary) VocaColors.TextSecondary else titleColor.copy(alpha = 0.72f),
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(Spacing.s))
            trailing()
        }
    }
}
