package com.vocamoney.feature.dashboard

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.vocamoney.R
import com.vocamoney.core.designsystem.GlassCard
import com.vocamoney.core.designsystem.HeroHeader
import com.vocamoney.core.designsystem.IconBadge
import com.vocamoney.core.designsystem.PillTone
import com.vocamoney.core.designsystem.Spacing
import com.vocamoney.core.designsystem.StatusPill
import com.vocamoney.core.designsystem.VocaColors
import com.vocamoney.core.designsystem.VocaType

/**
 * S04/S11 in the Figma style. Totals of confirmed entries arrive in slice L5; until then the
 * hero shows 0đ, which is true because L0 cannot create entries, and says so.
 */
@Composable
fun DashboardScreen(onStartVoice: () -> Unit) {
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
                        .background(VocaColors.OnLime),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Person, contentDescription = null, tint = VocaColors.Lime, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.size(12.dp))
                Column {
                    Text(stringResource(R.string.dashboard_greeting), style = MaterialTheme.typography.bodyMedium, color = VocaColors.OnLime.copy(alpha = 0.72f))
                    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium)
                }
            }
            Spacer(Modifier.height(Spacing.s))
            Text(stringResource(R.string.dashboard_spent_label), style = MaterialTheme.typography.bodyLarge, color = VocaColors.OnLime.copy(alpha = 0.78f))
            Text(stringResource(R.string.dashboard_zero_amount), style = VocaType.AmountXl)
            StatusPill(stringResource(R.string.dashboard_empty), PillTone.OnAccent)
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
                    IconBadge(Icons.Outlined.PieChart)
                    Spacer(Modifier.size(12.dp))
                    Text(stringResource(R.string.dashboard_by_category), style = MaterialTheme.typography.titleLarge)
                }
                Text(stringResource(R.string.dashboard_by_category_later), style = MaterialTheme.typography.bodyMedium, color = VocaColors.TextSecondary)
            }
        }
    }
}

/** "Nói một câu…" card: a black card inside the lime hero with the white "Nhấn để nói" pill. */
@Composable
private fun SayCard(onStartVoice: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(VocaColors.OnLime)
            .padding(Spacing.m),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.dashboard_say_hint), style = MaterialTheme.typography.titleMedium, color = VocaColors.TextPrimary)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 58.dp)
                .clip(CircleShape)
                .background(VocaColors.Paper)
                .clickable(role = Role.Button, onClick = onStartVoice)
                .padding(start = 5.dp, end = 14.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(48.dp).clip(CircleShape).background(VocaColors.Lime),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Mic, contentDescription = null, tint = VocaColors.OnLime, modifier = Modifier.size(20.dp))
            }
            Text(
                stringResource(R.string.dashboard_tap_to_speak),
                style = MaterialTheme.typography.labelLarge,
                color = VocaColors.OnPaper,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
            )
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = VocaColors.OnPaper)
        }
    }
}

/** Coral card for the bank inbox (UF-08). It is optional and arrives in Sprint 3, and it says so. */
@Composable
private fun BankInboxCard() {
    val shape = RoundedCornerShape(24.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(VocaColors.Coral)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(44.dp).clip(CircleShape).background(VocaColors.OnCoral),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.Inbox, contentDescription = null, tint = VocaColors.Coral, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.size(12.dp))
        Column {
            Text(stringResource(R.string.dashboard_bank_title), style = MaterialTheme.typography.titleMedium, color = VocaColors.OnCoral)
            Text(stringResource(R.string.dashboard_bank_later), style = MaterialTheme.typography.bodyMedium, color = VocaColors.OnCoral.copy(alpha = 0.8f))
        }
    }
}
