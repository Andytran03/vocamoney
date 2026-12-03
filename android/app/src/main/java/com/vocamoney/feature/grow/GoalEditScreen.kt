package com.vocamoney.feature.grow

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.vocamoney.core.designsystem.DuoIcon
import com.vocamoney.core.designsystem.GlassCard
import com.vocamoney.core.designsystem.NeonButton
import com.vocamoney.core.designsystem.Spacing
import com.vocamoney.core.designsystem.VocaColors
import com.vocamoney.domain.saving.GoalDraft
import com.vocamoney.domain.saving.GoalError
import com.vocamoney.domain.saving.GoalPriority
import com.vocamoney.domain.saving.GoalRules
import com.vocamoney.domain.saving.SavingPlan

@Composable
fun GoalEditRoute(viewModel: GoalEditViewModel, onDone: (String) -> Unit, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.savedId) {
        state.savedId?.let(onDone)
    }
    GoalEditScreen(state, viewModel::onChange, viewModel::onDeadlineMonths, viewModel::onSave, onBack)
}

@Composable
fun GoalEditScreen(
    state: GoalEditState,
    onChange: (GoalDraft) -> Unit,
    onDeadlineMonths: (Long?) -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    if (picking) {
        LocalDatePickerDialog(
            initial = state.draft.deadline ?: state.today,
            allow = { !it.isBefore(state.today) || it == state.original?.deadline },
            onPick = { onChange(state.draft.copy(deadline = it)) },
            onDismiss = { picking = false },
        )
    }
    val draft = state.draft
    val errors = if (state.showErrors) state.errors else emptySet()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = Spacing.gutter, vertical = Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        GrowHeader(stringResource(if (state.isEdit) R.string.goal_edit_title else R.string.goal_new_title), onBack)
        if (state.loading) return@Column

        GlassCard {
            val nameError = when {
                GoalError.NAME_BLANK in errors -> R.string.goal_name_error_blank
                GoalError.NAME_TOO_LONG in errors -> R.string.goal_name_error_long
                else -> null
            }
            OutlinedTextField(
                value = draft.name,
                onValueChange = { onChange(draft.copy(name = it)) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.goal_name)) },
                singleLine = true,
                enabled = !state.saving,
                isError = nameError != null,
                supportingText = when {
                    nameError != null -> { { Text(stringResource(nameError)) } }
                    state.duplicateName -> { { Text(stringResource(R.string.goal_name_duplicate), color = VocaColors.Pending) } }
                    else -> { { Text("${draft.name.trim().length}/${GoalRules.MAX_NAME_CHARS}") } }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                shape = RoundedCornerShape(16.dp),
            )
            val target = GoalRules.parseTarget(draft.targetText)
            OutlinedTextField(
                value = draft.targetText,
                onValueChange = { onChange(draft.copy(targetText = it)) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.goal_target)) },
                singleLine = true,
                enabled = !state.saving,
                isError = GoalError.TARGET_INVALID in errors,
                textStyle = MaterialTheme.typography.titleLarge,
                supportingText = {
                    Text(target?.format() ?: if (GoalError.TARGET_INVALID in errors) stringResource(R.string.goal_target_error) else "")
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                shape = RoundedCornerShape(16.dp),
            )

            Text(stringResource(R.string.goal_deadline_label), style = MaterialTheme.typography.labelMedium, color = VocaColors.TextMuted)
            ChipRow {
                FilterChip(selected = draft.deadline == null, onClick = { onDeadlineMonths(null) }, label = { Text(stringResource(R.string.goal_deadline_none)) })
                listOf(3L to R.string.goal_deadline_3m, 6L to R.string.goal_deadline_6m, 12L to R.string.goal_deadline_1y).forEach { (months, label) ->
                    FilterChip(
                        selected = draft.deadline == state.today.plusMonths(months),
                        onClick = { onDeadlineMonths(months) },
                        label = { Text(stringResource(label)) },
                    )
                }
                FilterChip(
                    selected = false,
                    onClick = { picking = true },
                    label = { Text(draft.deadline?.let { formatDay(it) } ?: stringResource(R.string.goal_deadline_pick)) },
                )
            }
            if (GoalError.DEADLINE_PAST in errors) {
                Text(stringResource(R.string.goal_deadline_error), style = MaterialTheme.typography.bodySmall, color = VocaColors.Danger)
            }

            Text(stringResource(R.string.goal_priority_label), style = MaterialTheme.typography.labelMedium, color = VocaColors.TextMuted)
            ChipRow {
                GoalPriority.entries.forEach { p ->
                    FilterChip(selected = draft.priority == p, onClick = { onChange(draft.copy(priority = p)) }, label = { Text(stringResource(priorityLabel(p))) })
                }
            }

            Text(stringResource(R.string.goal_icon_label), style = MaterialTheme.typography.labelMedium, color = VocaColors.TextMuted)
            ChipRow {
                GoalRules.ICON_KEYS.forEach { key ->
                    FilterChip(
                        selected = draft.iconKey == key,
                        onClick = { onChange(draft.copy(iconKey = key)) },
                        label = { DuoIcon(goalGlyph(key), contentDescription = key.lowercase(), modifier = Modifier.size(22.dp)) },
                    )
                }
            }
        }

        val plan = state.plan
        if (plan != null && plan != SavingPlan.NoDeadline) {
            GlassCard {
                Text(stringResource(R.string.goal_plan_preview), style = MaterialTheme.typography.titleMedium)
                val target = GoalRules.parseTarget(draft.targetText)?.dong ?: 0
                PlanText(plan, (target - state.originalNet).coerceAtLeast(0))
            }
        }
        if (state.planChanged) {
            Text(stringResource(R.string.goal_plan_changed), style = MaterialTheme.typography.bodyMedium, color = VocaColors.Pending)
        }
        if (state.failed) {
            Text(
                stringResource(R.string.goal_save_failed),
                style = MaterialTheme.typography.bodyLarge,
                color = VocaColors.Danger,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
            )
        }
        NeonButton(
            text = stringResource(R.string.goal_save),
            onClick = onSave,
            enabled = !state.saving && (!state.showErrors || state.canSave),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
internal fun ChipRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        content()
    }
}
