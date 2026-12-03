package com.vocamoney.feature.grow

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.vocamoney.R
import com.vocamoney.core.designsystem.DuoGlyph
import com.vocamoney.core.designsystem.PillTone
import com.vocamoney.core.designsystem.StatusPill
import com.vocamoney.core.designsystem.VocaColors
import com.vocamoney.core.designsystem.formatVnd
import com.vocamoney.domain.saving.GoalLifecycle
import com.vocamoney.domain.saving.GoalPriority
import com.vocamoney.domain.saving.GoalProgress
import com.vocamoney.domain.saving.SavingGoal
import com.vocamoney.domain.saving.SavingPlan
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private val DayFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

internal fun formatDay(date: LocalDate): String = date.format(DayFormat)

internal fun goalGlyph(iconKey: String): DuoGlyph = DuoGlyph.entries.firstOrNull { it.name == iconKey } ?: DuoGlyph.WALLET

/** Signed amount that never hides a negative value. */
internal fun signedVnd(dong: Long): String = if (dong < 0) "−" + formatVnd(-dong) else formatVnd(dong)

internal fun priorityLabel(priority: GoalPriority): Int = when (priority) {
    GoalPriority.HIGH -> R.string.goal_priority_high
    GoalPriority.NORMAL -> R.string.goal_priority_normal
    GoalPriority.LOW -> R.string.goal_priority_low
}

/** Progress bar capped at 100%, with the real numbers for TalkBack. */
@Composable
internal fun GoalProgressBar(progress: GoalProgress, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.goal_progress_a11y, formatVnd(progress.netDong.coerceAtLeast(0)), formatVnd(progress.targetDong), progress.percent)
    Box(
        modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(CircleShape)
            .background(VocaColors.Surface2)
            .semantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(progress.barFraction, 0f..1f)
            },
    ) {
        if (progress.barFraction > 0f) {
            Box(
                Modifier
                    .fillMaxWidth(progress.barFraction)
                    .height(8.dp)
                    .clip(CircleShape)
                    .background(VocaColors.BrandGreen),
            )
        }
    }
}

/** State pill in words, not only colour. */
@Composable
internal fun GoalStatePill(goal: SavingGoal, progress: GoalProgress) {
    when {
        goal.lifecycle == GoalLifecycle.ARCHIVED -> StatusPill(stringResource(R.string.goal_state_archived), PillTone.Neutral)
        progress.reached -> StatusPill(stringResource(R.string.goal_state_reached), PillTone.Success)
        goal.lifecycle == GoalLifecycle.PAUSED -> StatusPill(stringResource(R.string.goal_state_paused), PillTone.Neutral)
        progress.overdue -> StatusPill(stringResource(R.string.goal_state_overdue), PillTone.Pending)
        else -> StatusPill(stringResource(R.string.goal_state_active), PillTone.Success)
    }
}

@Composable
internal fun PlanText(plan: SavingPlan, remainingDong: Long) {
    when (plan) {
        SavingPlan.NoDeadline -> Text(stringResource(R.string.plan_no_deadline), style = MaterialTheme.typography.bodyMedium, color = VocaColors.TextSecondary)
        SavingPlan.PastDeadline -> Text(stringResource(R.string.plan_past), style = MaterialTheme.typography.bodyMedium, color = VocaColors.Pending)
        SavingPlan.Reached -> Text(stringResource(R.string.plan_reached), style = MaterialTheme.typography.bodyMedium, color = VocaColors.BrandGreen)
        is SavingPlan.Rates -> {
            Text(
                stringResource(R.string.plan_days_left, plan.days.toInt(), formatVnd(remainingDong)),
                style = MaterialTheme.typography.bodyMedium,
                color = VocaColors.TextSecondary,
            )
            Text(
                stringResource(R.string.plan_rates, formatVnd(plan.dailyDong), formatVnd(plan.weeklyDong), formatVnd(plan.monthlyDong)),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(stringResource(R.string.plan_disclaimer), style = MaterialTheme.typography.bodySmall, color = VocaColors.TextMuted)
        }
    }
}

/** Material date picker working in local dates. [allow] limits which days can be picked. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LocalDatePickerDialog(
    initial: LocalDate,
    allow: (LocalDate) -> Boolean,
    onPick: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                allow(Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate())
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onDismiss()
            }) { Text(stringResource(R.string.date_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.date_cancel)) } },
    ) {
        DatePicker(state = state)
    }
}
