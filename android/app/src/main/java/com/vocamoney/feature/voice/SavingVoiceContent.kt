package com.vocamoney.feature.voice

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vocamoney.R
import com.vocamoney.core.designsystem.DuoGlyph
import com.vocamoney.core.designsystem.EmptyHalo
import com.vocamoney.core.designsystem.GlassCard
import com.vocamoney.core.designsystem.NeonButton
import com.vocamoney.core.designsystem.Spacing
import com.vocamoney.core.designsystem.VocaColors
import com.vocamoney.core.designsystem.VocaType
import com.vocamoney.core.designsystem.formatVnd
import com.vocamoney.domain.saving.GoalError
import com.vocamoney.domain.saving.GoalRules
import com.vocamoney.domain.saving.SavingClarification
import com.vocamoney.domain.saving.SavingEntryKind
import com.vocamoney.domain.saving.SavingRejection
import java.time.format.DateTimeFormatter

private val DayFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

internal fun savingClarifyText(reason: SavingClarification): Int = when (reason) {
    SavingClarification.GOAL_MISSING -> R.string.voice_saving_goal_missing
    SavingClarification.NAME_MISSING -> R.string.voice_saving_name_missing
    SavingClarification.AMOUNT_MISSING -> R.string.voice_saving_amount_missing
    SavingClarification.AMOUNT_AMBIGUOUS -> R.string.voice_clarify_ambiguous
    SavingClarification.AMOUNT_INVALID -> R.string.voice_saving_amount_invalid
    SavingClarification.MIXED -> R.string.voice_saving_mixed
}

/** S2 confirmation: every field editable, nothing written before "Xác nhận" (spec v2.1 §5). */
@Composable
internal fun SavingPreviewContent(
    state: VoiceUiState.SavingPreview,
    onChange: (SavingProposal) -> Unit,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    val proposal = state.proposal
    val title = when (proposal) {
        is SavingProposal.NewGoal -> R.string.voice_saving_new_goal
        is SavingProposal.Move -> if (proposal.kind == SavingEntryKind.ALLOCATE) R.string.voice_saving_allocate else R.string.voice_saving_release
    }
    Text(stringResource(title), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
    Text(
        stringResource(R.string.voice_heard, state.origin.transcript),
        style = MaterialTheme.typography.bodyLarge,
        color = VocaColors.TextSecondary,
        textAlign = TextAlign.Center,
    )
    GlassCard {
        when (proposal) {
            is SavingProposal.NewGoal -> {
                val errors = GoalRules.errors(com.vocamoney.domain.saving.GoalDraft(proposal.name, proposal.targetText, proposal.deadline), state.today)
                OutlinedTextField(
                    value = proposal.name,
                    onValueChange = { onChange(proposal.copy(name = it.take(GoalRules.MAX_NAME_CHARS + 10))) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.goal_name)) },
                    singleLine = true,
                    enabled = !state.saving,
                    isError = GoalError.NAME_BLANK in errors || GoalError.NAME_TOO_LONG in errors,
                    shape = RoundedCornerShape(16.dp),
                )
                AmountField(proposal.targetText, R.string.goal_target, !state.saving) { onChange(proposal.copy(targetText = it)) }
                Text(stringResource(R.string.goal_deadline_label), style = MaterialTheme.typography.labelMedium, color = VocaColors.TextMuted)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    FilterChip(
                        selected = proposal.deadline == null,
                        onClick = { onChange(proposal.copy(deadline = null)) },
                        enabled = !state.saving,
                        label = { Text(stringResource(R.string.goal_deadline_none)) },
                    )
                    proposal.deadline?.let {
                        FilterChip(selected = true, onClick = {}, enabled = !state.saving, label = { Text(it.format(DayFormat)) })
                    }
                }
                Text(stringResource(R.string.voice_saving_deadline_note), style = MaterialTheme.typography.bodySmall, color = VocaColors.TextMuted)
            }
            is SavingProposal.Move -> {
                AmountField(proposal.amountText, R.string.move_amount, !state.saving) { onChange(proposal.copy(amountText = it)) }
                Text(stringResource(R.string.voice_saving_pick_goal), style = MaterialTheme.typography.labelMedium, color = VocaColors.TextMuted)
                if (proposal.goalId == null) {
                    Text(
                        if (state.goals.isEmpty()) {
                            stringResource(R.string.voice_saving_no_goals)
                        } else {
                            stringResource(R.string.voice_saving_which_goal, proposal.goalWords)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = VocaColors.Pending,
                    )
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    state.goals.forEach { goal ->
                        FilterChip(
                            selected = goal.id == proposal.goalId,
                            onClick = { onChange(proposal.copy(goalId = goal.id)) },
                            enabled = !state.saving,
                            label = { Text(goal.name) },
                        )
                    }
                }
                Text(stringResource(R.string.voice_saving_today), style = MaterialTheme.typography.bodySmall, color = VocaColors.TextMuted)
            }
        }
        Text(stringResource(R.string.goal_self_reported), style = MaterialTheme.typography.bodySmall, color = VocaColors.TextMuted)
    }
    state.failure?.let { failure ->
        Text(
            when (failure) {
                SavingFailure.Conflict -> stringResource(R.string.move_conflict)
                SavingFailure.Failed -> stringResource(R.string.move_failed)
                is SavingFailure.Rejected -> when (failure.reason) {
                    SavingRejection.EXCEEDS_NET -> stringResource(R.string.voice_saving_exceeds)
                    SavingRejection.GOAL_PAUSED -> stringResource(R.string.reject_paused)
                    SavingRejection.GOAL_ARCHIVED -> stringResource(R.string.reject_archived)
                    else -> stringResource(R.string.reject_other)
                }
            },
            style = MaterialTheme.typography.bodyLarge,
            color = VocaColors.Danger,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
        )
    }
    NeonButton(
        text = stringResource(R.string.voice_saving_confirm),
        onClick = onConfirm,
        enabled = state.canSave,
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.s),
    )
    TextButton(onClick = onCancel, enabled = !state.saving) {
        Text(stringResource(R.string.preview_cancel), style = MaterialTheme.typography.labelLarge, color = VocaColors.TextSecondary)
    }
}

@Composable
private fun AmountField(value: String, label: Int, enabled: Boolean, onChange: (String) -> Unit) {
    val amount = GoalRules.parseAmount(value)
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(24)) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(label)) },
        singleLine = true,
        enabled = enabled,
        isError = amount == null,
        textStyle = MaterialTheme.typography.titleLarge,
        supportingText = { Text(amount?.format() ?: stringResource(R.string.move_amount_error)) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        shape = RoundedCornerShape(16.dp),
    )
}

@Composable
internal fun SavingSavedContent(state: VoiceUiState.SavingSaved, onRecordAnother: () -> Unit, onOpenGoal: (String) -> Unit) {
    Spacer(Modifier.size(Spacing.xl))
    EmptyHalo(DuoGlyph.CHECK)
    Text(
        stringResource(
            when (state.kind) {
                null -> R.string.voice_saving_created
                SavingEntryKind.ALLOCATE -> R.string.voice_saving_allocated
                SavingEntryKind.RELEASE -> R.string.voice_saving_released
            },
            state.goalName,
        ),
        style = MaterialTheme.typography.headlineSmall,
        textAlign = TextAlign.Center,
        modifier = Modifier.semantics {
            heading()
            liveRegion = LiveRegionMode.Polite
        },
    )
    Text(formatVnd(state.amountDong), style = VocaType.AmountXl)
    if (state.alreadySaved) {
        Text(stringResource(R.string.move_already), style = MaterialTheme.typography.bodyLarge, color = VocaColors.TextSecondary)
    }
    NeonButton(text = stringResource(R.string.saved_again), onClick = onRecordAnother, modifier = Modifier.fillMaxWidth().padding(top = Spacing.m))
    TextButton(onClick = { onOpenGoal(state.goalId) }) {
        Text(stringResource(R.string.voice_saving_open_goal), style = MaterialTheme.typography.labelLarge, color = VocaColors.BrandGreen)
    }
}
