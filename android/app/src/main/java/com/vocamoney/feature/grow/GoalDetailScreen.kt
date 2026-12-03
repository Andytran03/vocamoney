package com.vocamoney.feature.grow

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vocamoney.R
import com.vocamoney.core.designsystem.GlassCard
import com.vocamoney.core.designsystem.IconBadge
import com.vocamoney.core.designsystem.NeonButton
import com.vocamoney.core.designsystem.SectionLabel
import com.vocamoney.core.designsystem.Spacing
import com.vocamoney.core.designsystem.VocaColors
import com.vocamoney.core.designsystem.VocaType
import com.vocamoney.core.designsystem.formatVnd
import com.vocamoney.domain.ledger.HistoryGrouping
import com.vocamoney.domain.parser.ParseContext
import com.vocamoney.domain.saving.GoalLifecycle
import com.vocamoney.domain.saving.SavingEntryKind
import com.vocamoney.domain.saving.SavingEntryLine
import com.vocamoney.domain.saving.SavingRejection
import java.time.Instant
import java.time.ZoneId

private val DetailZone: ZoneId = ZoneId.of(ParseContext.DEFAULT_ZONE)

@Composable
fun GoalDetailRoute(viewModel: GoalDetailViewModel, onEdit: () -> Unit, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.deleted) {
        if (state.deleted) onBack()
    }
    GoalDetailScreen(
        state = state,
        actions = GoalDetailActions(
            onBack = onBack,
            onEdit = onEdit,
            onOpenSheet = viewModel::openSheet,
            onSheetChange = viewModel::onSheetChange,
            onCloseSheet = viewModel::closeSheet,
            onConfirmMove = viewModel::onConfirmMove,
            onReverse = viewModel::onReverse,
            onPause = viewModel::onPause,
            onResume = viewModel::onResume,
            onArchive = viewModel::onArchive,
            onDelete = viewModel::onDelete,
        ),
    )
}

class GoalDetailActions(
    val onBack: () -> Unit = {},
    val onEdit: () -> Unit = {},
    val onOpenSheet: (SavingEntryKind, Long?) -> Unit = { _, _ -> },
    val onSheetChange: (MoveSheet) -> Unit = {},
    val onCloseSheet: () -> Unit = {},
    val onConfirmMove: () -> Unit = {},
    val onReverse: (String) -> Unit = {},
    val onPause: () -> Unit = {},
    val onResume: () -> Unit = {},
    val onArchive: () -> Unit = {},
    val onDelete: () -> Unit = {},
)

@Composable
fun GoalDetailScreen(state: GoalDetailState, actions: GoalDetailActions) {
    var reversing by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    val goal = state.goal
    val progress = state.progress

    reversing?.let { id ->
        val entry = state.entries.firstOrNull { it.id == id }
        if (entry == null) {
            reversing = null
        } else {
            AlertDialog(
                onDismissRequest = { reversing = null },
                title = { Text(stringResource(R.string.goal_entry_undo_title)) },
                text = { Text(stringResource(R.string.goal_entry_undo_body, formatVnd(entry.amountDong), formatDay(entry.effectiveLocal))) },
                confirmButton = {
                    TextButton(onClick = {
                        reversing = null
                        actions.onReverse(id)
                    }) { Text(stringResource(R.string.goal_confirm)) }
                },
                dismissButton = { TextButton(onClick = { reversing = null }) { Text(stringResource(R.string.goal_cancel)) } },
            )
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.goal_delete_title)) },
            text = { Text(stringResource(R.string.goal_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    actions.onDelete()
                }) { Text(stringResource(R.string.goal_delete), color = VocaColors.Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.goal_cancel)) } },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = Spacing.gutter, vertical = Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        GrowHeader(goal?.name ?: stringResource(R.string.grow_title), actions.onBack)
        if (state.loading) return@Column
        if (goal == null || progress == null) {
            Text(stringResource(R.string.goal_detail_missing), style = MaterialTheme.typography.bodyLarge, color = VocaColors.TextSecondary)
            return@Column
        }

        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(goalGlyph(goal.iconKey))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(priorityLabel(goal.priority)), style = MaterialTheme.typography.bodyMedium, color = VocaColors.TextSecondary)
                    Text(
                        goal.deadline?.let { stringResource(R.string.goal_deadline, formatDay(it)) } ?: stringResource(R.string.goal_no_deadline),
                        style = MaterialTheme.typography.bodySmall,
                        color = VocaColors.TextMuted,
                    )
                }
                GoalStatePill(goal, progress)
            }
            Text(signedVnd(progress.netDong), style = VocaType.AmountXl)
            Text(
                stringResource(R.string.goal_progress, "${progress.percent}%", formatVnd(goal.targetDong)),
                style = MaterialTheme.typography.bodyLarge,
                color = VocaColors.TextSecondary,
            )
            GoalProgressBar(progress)
            if (progress.remainingDong > 0) {
                Text(stringResource(R.string.goal_remaining, formatVnd(progress.remainingDong)), style = MaterialTheme.typography.bodyMedium)
            }
            Text(stringResource(R.string.goal_self_reported), style = MaterialTheme.typography.bodySmall, color = VocaColors.TextMuted)
        }

        state.plan?.let { plan ->
            if (goal.lifecycle != GoalLifecycle.ARCHIVED) {
                GlassCard { PlanText(plan, progress.remainingDong) }
            }
        }

        when (goal.lifecycle) {
            GoalLifecycle.PAUSED -> Text(stringResource(R.string.goal_paused_note), style = MaterialTheme.typography.bodyMedium, color = VocaColors.Pending)
            GoalLifecycle.ARCHIVED -> Text(stringResource(R.string.goal_archived_note), style = MaterialTheme.typography.bodyMedium, color = VocaColors.TextSecondary)
            GoalLifecycle.ACTIVE -> Unit
        }

        state.message?.let { MessageLine(it) }

        val sheet = state.sheet
        if (sheet != null) {
            MoveSheetCard(state, sheet, actions)
        } else if (goal.lifecycle != GoalLifecycle.ARCHIVED) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                NeonButton(
                    text = stringResource(R.string.goal_allocate),
                    onClick = { actions.onOpenSheet(SavingEntryKind.ALLOCATE, null) },
                    enabled = goal.lifecycle == GoalLifecycle.ACTIVE && !state.busy,
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(
                    onClick = { actions.onOpenSheet(SavingEntryKind.RELEASE, null) },
                    enabled = state.net > 0 && !state.busy,
                    modifier = Modifier.weight(1f).padding(top = 2.dp),
                ) { Text(stringResource(R.string.goal_release)) }
            }
        }

        if (goal.lifecycle != GoalLifecycle.ARCHIVED) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = actions.onEdit, enabled = !state.busy) { Text(stringResource(R.string.goal_edit)) }
                if (goal.lifecycle == GoalLifecycle.ACTIVE) {
                    TextButton(onClick = actions.onPause, enabled = !state.busy) { Text(stringResource(R.string.goal_pause)) }
                } else {
                    TextButton(onClick = actions.onResume, enabled = !state.busy) { Text(stringResource(R.string.goal_resume)) }
                }
                TextButton(onClick = actions.onArchive, enabled = !state.busy) { Text(stringResource(R.string.goal_archive)) }
            }
            if (state.entries.isEmpty()) {
                TextButton(onClick = { confirmDelete = true }, enabled = !state.busy) {
                    Text(stringResource(R.string.goal_delete), color = VocaColors.Danger)
                }
            }
        }

        SectionLabel(stringResource(R.string.goal_history), Modifier.fillMaxWidth())
        if (state.entries.isEmpty()) {
            Text(stringResource(R.string.goal_history_empty), style = MaterialTheme.typography.bodyMedium, color = VocaColors.TextSecondary)
        } else {
            GlassCard {
                state.entries.forEachIndexed { index, entry ->
                    if (index > 0) HorizontalDivider(color = VocaColors.BorderSubtle)
                    EntryRow(
                        entry = entry,
                        reversed = entry.id in state.reversedIds,
                        canReverse = state.canReverse(entry) && !state.busy,
                        onReverse = { reversing = entry.id },
                    )
                }
            }
        }
    }
}

@Composable
private fun MessageLine(message: GoalMessage) {
    val (text, error) = when (message) {
        GoalMessage.Done -> stringResource(R.string.move_done) to false
        GoalMessage.Already -> stringResource(R.string.move_already) to false
        GoalMessage.Conflict -> stringResource(R.string.move_conflict) to true
        GoalMessage.Failed -> stringResource(R.string.move_failed) to true
        is GoalMessage.Rejected -> when (message.reason) {
            SavingRejection.EXCEEDS_NET -> stringResource(R.string.reject_exceeds_net, formatVnd(message.netDong))
            SavingRejection.GOAL_PAUSED -> stringResource(R.string.reject_paused)
            SavingRejection.GOAL_ARCHIVED -> stringResource(R.string.reject_archived)
            SavingRejection.DATE_IN_FUTURE -> stringResource(R.string.reject_future)
            SavingRejection.AMOUNT_INVALID -> stringResource(R.string.reject_amount)
            SavingRejection.ALREADY_REVERSED -> stringResource(R.string.reject_already_reversed)
            SavingRejection.ARCHIVE_NEEDS_ZERO_NET -> stringResource(R.string.goal_archive_needs_zero, formatVnd(message.netDong))
            else -> stringResource(R.string.reject_other)
        } to true
    }
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = if (error) VocaColors.Danger else VocaColors.BrandGreen,
        modifier = Modifier.semantics { liveRegion = if (error) LiveRegionMode.Assertive else LiveRegionMode.Polite },
    )
    if (message is GoalMessage.Rejected && message.reason == SavingRejection.ARCHIVE_NEEDS_ZERO_NET && message.netDong > 0) {
        // Offer "rút hết" before archiving (AC07).
        ReleaseAllHint(message.netDong)
    }
}

@Composable
private fun ReleaseAllHint(netDong: Long) {
    Text(stringResource(R.string.goal_release_all, formatVnd(netDong)), style = MaterialTheme.typography.bodyMedium, color = VocaColors.TextSecondary)
}

@Composable
private fun MoveSheetCard(state: GoalDetailState, sheet: MoveSheet, actions: GoalDetailActions) {
    val goal = state.goal ?: return
    var picking by rememberSaveable { mutableStateOf(false) }
    if (picking) {
        LocalDatePickerDialog(
            initial = sheet.date,
            allow = { !it.isAfter(state.today) },
            onPick = { actions.onSheetChange(sheet.copy(date = it)) },
            onDismiss = { picking = false },
        )
    }
    val allocate = sheet.kind == SavingEntryKind.ALLOCATE
    GlassCard {
        Text(
            stringResource(if (allocate) R.string.move_allocate_title else R.string.move_release_title, goal.name),
            style = MaterialTheme.typography.titleLarge,
        )
        val amount = sheet.amountDong
        OutlinedTextField(
            value = sheet.amountText,
            onValueChange = { actions.onSheetChange(sheet.copy(amountText = it)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.move_amount)) },
            singleLine = true,
            enabled = !sheet.busy,
            isError = sheet.amountText.isNotBlank() && amount == null,
            textStyle = MaterialTheme.typography.titleLarge,
            supportingText = {
                Text(
                    when {
                        amount != null -> formatVnd(amount)
                        sheet.amountText.isNotBlank() -> stringResource(R.string.move_amount_error)
                        else -> ""
                    },
                )
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
            shape = RoundedCornerShape(16.dp),
        )
        Text(stringResource(R.string.move_date), style = MaterialTheme.typography.labelMedium, color = VocaColors.TextMuted)
        ChipRow {
            FilterChip(
                selected = sheet.date == state.today,
                onClick = { actions.onSheetChange(sheet.copy(date = state.today)) },
                enabled = !sheet.busy,
                label = { Text(stringResource(R.string.move_today)) },
            )
            FilterChip(
                selected = sheet.date == state.today.minusDays(1),
                onClick = { actions.onSheetChange(sheet.copy(date = state.today.minusDays(1))) },
                enabled = !sheet.busy,
                label = { Text(stringResource(R.string.move_yesterday)) },
            )
            FilterChip(
                selected = sheet.date.isBefore(state.today.minusDays(1)),
                onClick = { picking = true },
                enabled = !sheet.busy,
                label = { Text(if (sheet.date.isBefore(state.today.minusDays(1))) formatDay(sheet.date) else stringResource(R.string.goal_deadline_pick)) },
            )
        }
        OutlinedTextField(
            value = sheet.note,
            onValueChange = { actions.onSheetChange(sheet.copy(note = it)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.move_note)) },
            singleLine = true,
            enabled = !sheet.busy,
            shape = RoundedCornerShape(16.dp),
        )
        state.previewNet?.let { after ->
            Text(
                stringResource(R.string.move_preview, signedVnd(after), formatVnd(goal.targetDong)),
                style = MaterialTheme.typography.bodyLarge,
                color = if (after < 0) VocaColors.Danger else VocaColors.TextSecondary,
            )
        }
        val overNet = !allocate && amount != null && amount > state.net
        if (overNet) {
            Text(stringResource(R.string.reject_exceeds_net, formatVnd(state.net)), style = MaterialTheme.typography.bodyMedium, color = VocaColors.Danger)
        }
        NeonButton(
            text = stringResource(if (allocate) R.string.move_confirm_allocate else R.string.move_confirm_release),
            onClick = actions.onConfirmMove,
            enabled = amount != null && !overNet && !sheet.busy,
            modifier = Modifier.fillMaxWidth(),
        )
        if (!allocate && state.net > 0 && amount != state.net) {
            TextButton(onClick = { actions.onSheetChange(sheet.copy(amountText = state.net.toString())) }, enabled = !sheet.busy) {
                Text(stringResource(R.string.goal_release_all, formatVnd(state.net)))
            }
        }
        TextButton(onClick = actions.onCloseSheet, enabled = !sheet.busy, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(stringResource(R.string.goal_cancel), color = VocaColors.TextSecondary)
        }
    }
}

@Composable
private fun EntryRow(entry: SavingEntryLine, reversed: Boolean, canReverse: Boolean, onReverse: () -> Unit) {
    val allocate = entry.kind == SavingEntryKind.ALLOCATE
    val title = when {
        entry.reversalOf != null -> stringResource(R.string.goal_entry_reversal)
        allocate -> stringResource(R.string.goal_entry_allocate)
        else -> stringResource(R.string.goal_entry_release)
    }
    Column(Modifier.padding(vertical = Spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                entry.note?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = VocaColors.TextSecondary) }
                Text(
                    stringResource(R.string.goal_entry_meta, formatDay(entry.effectiveLocal), createdAt(entry.createdAtUtc)),
                    style = MaterialTheme.typography.bodySmall,
                    color = VocaColors.TextMuted,
                )
            }
            Text(
                (if (allocate) "+" else "−") + formatVnd(entry.amountDong),
                style = MaterialTheme.typography.titleMedium,
                color = if (allocate) VocaColors.BrandGreen else VocaColors.TextPrimary,
            )
        }
        if (reversed) {
            Text(stringResource(R.string.goal_entry_reversed), style = MaterialTheme.typography.labelMedium, color = VocaColors.TextMuted)
        } else if (canReverse) {
            TextButton(onClick = onReverse) {
                Text(stringResource(R.string.goal_entry_undo), style = MaterialTheme.typography.labelLarge, color = VocaColors.TextSecondary)
            }
        }
    }
}

private fun createdAt(utcMillis: Long): String {
    val day = Instant.ofEpochMilli(utcMillis).atZone(DetailZone).toLocalDate()
    return "${formatDay(day)} ${HistoryGrouping.timeLabel(utcMillis, DetailZone)}"
}
