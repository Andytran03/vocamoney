package com.vocamoney.feature.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.vocamoney.R
import com.vocamoney.core.designsystem.DuoGlyph
import com.vocamoney.core.designsystem.DuoIcon
import com.vocamoney.core.designsystem.GlassCard
import com.vocamoney.core.designsystem.HeroHeader
import com.vocamoney.core.designsystem.IconBadge
import com.vocamoney.core.designsystem.PillTone
import com.vocamoney.core.designsystem.Spacing
import com.vocamoney.core.designsystem.StatusPill
import com.vocamoney.core.designsystem.VocaColors
import com.vocamoney.core.designsystem.VocaType
import com.vocamoney.core.designsystem.formatVnd

/**
 * S04/S11 in the Figma style. The hero shows this month's confirmed spending (income and
 * transfers excluded, LED-05). Breakdowns by day and category arrive in slice L5.
 */
@Composable
fun DashboardScreen(spentThisMonthDong: Long, expenseCountThisMonth: Int, onStartVoice: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = Spacing.l),
    ) {
        HeroHeader {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(VocaColors.BrandGreen.copy(alpha = 0.16f))
                        .border(1.dp, VocaColors.BrandGreen.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    DuoIcon(DuoGlyph.USER, contentDescription = null, color = VocaColors.TextPrimary, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.size(12.dp))
                Column {
                    Text(stringResource(R.string.dashboard_greeting), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.75f))
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium)
                }
            }
            Spacer(Modifier.height(Spacing.s))
            Text(stringResource(R.string.dashboard_spent_label), style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.82f))
            Text(formatVnd(spentThisMonthDong), style = VocaType.AmountXl)
            if (expenseCountThisMonth == 0) {
                StatusPill(stringResource(R.string.dashboard_empty), PillTone.Neutral)
            } else {
                StatusPill(stringResource(R.string.dashboard_count_this_month, expenseCountThisMonth), PillTone.Success)
            }
            Spacer(Modifier.height(Spacing.s))
            SayCard(onStartVoice)
        }

        Column(
            modifier = Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.m),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BankInboxCard()
            GlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(DuoGlyph.PIE)
                    Spacer(Modifier.size(12.dp))
                    Text(stringResource(R.string.dashboard_by_category), style = MaterialTheme.typography.titleLarge)
                }
                Text(stringResource(R.string.dashboard_by_category_later), style = MaterialTheme.typography.bodyMedium, color = VocaColors.TextSecondary)
            }
        }
    }
}

/** "Nói một câu…" card with the white "Nhấn để nói" pill from S04. */
@Composable
private fun SayCard(onStartVoice: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(24.dp))
            .padding(Spacing.m),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.dashboard_say_hint), style = MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 58.dp)
                .clip(CircleShape)
                .background(Color.White)
                .clickable(role = Role.Button, onClick = onStartVoice)
                .padding(start = 5.dp, end = 14.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(48.dp).clip(CircleShape).background(VocaColors.GreenDeep),
                contentAlignment = Alignment.Center,
            ) {
                DuoIcon(DuoGlyph.MIC, contentDescription = null, color = VocaColors.BrandGreen, modifier = Modifier.size(22.dp))
            }
            Text(
                stringResource(R.string.dashboard_tap_to_speak),
                style = MaterialTheme.typography.labelLarge,
                color = Color(0xFF0B0F0D),
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
            )
            DuoIcon(DuoGlyph.CHEV, contentDescription = null, color = Color(0xFF0B0F0D), accent = VocaColors.GreenDeep, modifier = Modifier.size(24.dp))
        }
    }
}

/** Amber card for the bank inbox (UF-08). It is optional and arrives in Sprint 3, and it says so. */
@Composable
private fun BankInboxCard() {
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(VocaColors.Pending.copy(alpha = 0.14f), VocaColors.Pending.copy(alpha = 0.04f))))
            .border(1.dp, VocaColors.Pending.copy(alpha = 0.28f), shape)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f)),
            contentAlignment = Alignment.Center,
        ) {
            DuoIcon(DuoGlyph.INBOX, contentDescription = null, color = VocaColors.Pending, accent = VocaColors.Pending, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.size(12.dp))
        Column {
            Text(stringResource(R.string.dashboard_bank_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.dashboard_bank_later), style = MaterialTheme.typography.bodyMedium, color = VocaColors.Pending)
        }
    }
}
