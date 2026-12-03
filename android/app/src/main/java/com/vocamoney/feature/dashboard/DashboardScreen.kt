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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import com.vocamoney.core.designsystem.categoryGlyph
import com.vocamoney.core.designsystem.categoryLabel
import com.vocamoney.core.designsystem.formatVnd
import com.vocamoney.domain.ledger.CategoryShare
import com.vocamoney.domain.ledger.DashboardStats
import com.vocamoney.domain.ledger.DayTotal
import com.vocamoney.data.saving.GoalSummary
import com.vocamoney.data.saving.SavingRepository
import com.vocamoney.domain.saving.GoalLifecycle
import com.vocamoney.feature.grow.GoalProgressBar
import com.vocamoney.feature.grow.goalGlyph
import com.vocamoney.feature.grow.sortGoals
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * S04/S11 in the Figma style (slice L5). Only confirmed entries count; income is shown apart
 * and transfers between own accounts are not spending (LED-04, LED-05).
 */
@Composable
fun DashboardScreen(
    stats: DashboardStats,
    onStartVoice: () -> Unit,
    goals: List<GoalSummary>? = null,
    today: LocalDate = LocalDate.now(),
    onOpenGrow: () -> Unit = {},
    challenge: com.vocamoney.data.challenge.EnrollmentView? = null,
    bankPendingCount: Int = 0,
    onOpenBankInbox: () -> Unit = {},
) {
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
            Text(formatVnd(stats.monthExpense), style = VocaType.AmountXl)
            if (stats.monthExpenseCount == 0) {
                StatusPill(stringResource(R.string.dashboard_empty), PillTone.Neutral)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    StatusPill(stringResource(R.string.dashboard_count_this_month, stats.monthExpenseCount), PillTone.Success)
                    StatusPill(stringResource(R.string.dashboard_today, formatVnd(stats.todayExpense)), PillTone.Neutral)
                }
            }
            if (stats.monthIncome > 0) {
                Text(
                    stringResource(R.string.dashboard_income_line, formatVnd(stats.monthIncome), signedVnd(stats.monthNet)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.82f),
                )
            }
            Spacer(Modifier.height(Spacing.s))
            SayCard(onStartVoice)
        }

        Column(
            modifier = Modifier.padding(horizontal = Spacing.gutter, vertical = Spacing.m),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (goals != null) GrowCard(goals, today, onOpenGrow, challenge)
            // Only when something waits; one calm line, never a popup (BNK-08).
            if (bankPendingCount > 0) BankInboxCard(bankPendingCount, onOpenBankInbox)
            CategoryCard(stats.byCategory)
            WeekCard(stats.lastSevenDays)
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

/**
 * One compact Tích lũy card (spec v2.1 §2): the top open goal, or one call to action when there is
 * none. Real data or a truthful empty state, never a made-up figure.
 */
@Composable
private fun GrowCard(goals: List<GoalSummary>, today: LocalDate, onOpenGrow: () -> Unit, challenge: com.vocamoney.data.challenge.EnrollmentView?) {
    val top = sortGoals(goals.filter { it.goal.lifecycle != GoalLifecycle.ARCHIVED }).firstOrNull()
    GlassCard(modifier = Modifier.clickable(role = Role.Button, onClickLabel = stringResource(R.string.dashboard_grow_open), onClick = onOpenGrow)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(top?.let { goalGlyph(it.goal.iconKey) } ?: DuoGlyph.WALLET)
            Spacer(Modifier.size(12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.dashboard_grow_title), style = MaterialTheme.typography.titleLarge)
                Text(
                    stringResource(R.string.dashboard_grow_total, formatVnd(SavingRepository.totalEarmarked(goals))),
                    style = MaterialTheme.typography.bodyMedium,
                    color = VocaColors.TextSecondary,
                )
            }
            DuoIcon(DuoGlyph.CHEV, contentDescription = null, modifier = Modifier.size(22.dp))
        }
        if (top == null) {
            Text(stringResource(R.string.dashboard_grow_empty), style = MaterialTheme.typography.bodyMedium, color = VocaColors.TextSecondary)
        } else {
            val progress = SavingRepository.progress(top, today)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(top.goal.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text("${progress.percent}% · ${formatVnd(top.goal.targetDong)}", style = MaterialTheme.typography.bodyMedium, color = VocaColors.TextSecondary)
            }
            GoalProgressBar(progress)
        }
        // At most one challenge line, never a popup (spec §2).
        challenge?.snapshot?.template?.let { t ->
            Text(
                stringResource(
                    R.string.dashboard_challenge_line,
                    stringResource(com.vocamoney.feature.grow.templateTitle(t)),
                    stringResource(R.string.challenge_streak, challenge.evaluation.metDays, challenge.snapshot.durationDays, challenge.evaluation.currentStreak, challenge.evaluation.bestStreak),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = VocaColors.TextMuted,
            )
        }
    }
}

/** Amber card for the bank inbox (UF-08), shown only while payments wait for review. */
@Composable
private fun BankInboxCard(count: Int, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(role = Role.Button, onClick = onOpen)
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
            Text(stringResource(R.string.dashboard_bank_pending, count), style = MaterialTheme.typography.bodyMedium, color = VocaColors.Pending)
        }
    }
}

private fun signedVnd(dong: Long): String = if (dong < 0) "−" + formatVnd(-dong) else "+" + formatVnd(dong)

/** Spending by category this month as bars (S11). */
@Composable
private fun CategoryCard(shares: List<CategoryShare>) {
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(DuoGlyph.PIE)
            Spacer(Modifier.size(12.dp))
            Text(stringResource(R.string.dashboard_by_category), style = MaterialTheme.typography.titleLarge)
        }
        if (shares.isEmpty()) {
            Text(stringResource(R.string.dashboard_by_category_empty), style = MaterialTheme.typography.bodyMedium, color = VocaColors.TextSecondary)
        }
        shares.forEach { share ->
            Column(
                modifier = Modifier.semantics(mergeDescendants = true) {},
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(categoryGlyph(share.categoryId), size = 32.dp)
                    Spacer(Modifier.size(10.dp))
                    Text(categoryLabel(share.categoryId), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text("${share.percent}%", style = MaterialTheme.typography.bodyMedium, color = VocaColors.TextSecondary)
                    Spacer(Modifier.size(10.dp))
                    Text(formatVnd(share.totalDong), style = MaterialTheme.typography.titleMedium)
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(VocaColors.Surface2),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(share.percent.coerceIn(1, 100) / 100f)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(VocaColors.BrandGreen),
                    )
                }
            }
        }
    }
}

private val WeekdayVi = mapOf(
    DayOfWeek.MONDAY to "T2", DayOfWeek.TUESDAY to "T3", DayOfWeek.WEDNESDAY to "T4", DayOfWeek.THURSDAY to "T5",
    DayOfWeek.FRIDAY to "T6", DayOfWeek.SATURDAY to "T7", DayOfWeek.SUNDAY to "CN",
)

/** Spending per day for the last 7 days. The chart has one text description for screen readers. */
@Composable
private fun WeekCard(days: List<DayTotal>) {
    if (days.isEmpty()) return
    val max = days.maxOf { it.expenseDong }.coerceAtLeast(1)
    val description = days.joinToString("; ") { "${WeekdayVi[it.date.dayOfWeek]} ${formatVnd(it.expenseDong)}" }
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(DuoGlyph.CHART)
            Spacer(Modifier.size(12.dp))
            Text(stringResource(R.string.dashboard_week), style = MaterialTheme.typography.titleLarge)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
                .semantics { contentDescription = description },
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            days.forEachIndexed { index, day ->
                val isToday = index == days.lastIndex
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Bottom),
                ) {
                    val fraction = day.expenseDong.toFloat() / max.toFloat()
                    Box(
                        Modifier
                            .fillMaxWidth(0.62f)
                            .height((96 * fraction).coerceAtLeast(3f).dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isToday) VocaColors.BrandGreen else VocaColors.BrandGreen.copy(alpha = 0.35f)),
                    )
                    Text(
                        WeekdayVi.getValue(day.date.dayOfWeek),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isToday) VocaColors.TextPrimary else VocaColors.TextMuted,
                    )
                }
            }
        }
    }
}
