package com.vocamoney.feature.grow

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vocamoney.R
import com.vocamoney.core.designsystem.DuoGlyph
import com.vocamoney.core.designsystem.GlassCard
import com.vocamoney.core.designsystem.IconBadge
import com.vocamoney.core.designsystem.NeonButton
import com.vocamoney.core.designsystem.PillTone
import com.vocamoney.core.designsystem.SectionLabel
import com.vocamoney.core.designsystem.Spacing
import com.vocamoney.core.designsystem.StatusPill
import com.vocamoney.core.designsystem.VocaColors
import com.vocamoney.core.designsystem.categoryLabel
import com.vocamoney.core.designsystem.formatVnd
import com.vocamoney.data.challenge.EnrollError
import com.vocamoney.data.challenge.EnrollmentView
import com.vocamoney.domain.challenge.CapRisk
import com.vocamoney.domain.challenge.ChallengeTemplate
import com.vocamoney.domain.challenge.DayResult
import com.vocamoney.domain.challenge.DayState
import com.vocamoney.domain.challenge.EnrollmentLifecycle
import com.vocamoney.domain.challenge.RuleType
import com.vocamoney.domain.ledger.EditableItem
import com.vocamoney.domain.model.EntryType
import com.vocamoney.domain.saving.GoalLifecycle
import java.time.LocalDate

internal fun templateTitle(t: ChallengeTemplate): Int = when (t) {
    ChallengeTemplate.SAVE_DAILY -> R.string.challenge_save_daily
    ChallengeTemplate.NO_SPEND -> R.string.challenge_no_spend
    ChallengeTemplate.CATEGORY_CAP -> R.string.challenge_cap
}

private fun templateRule(t: ChallengeTemplate): Int = when (t) {
    ChallengeTemplate.SAVE_DAILY -> R.string.challenge_save_daily_rule
    ChallengeTemplate.NO_SPEND -> R.string.challenge_no_spend_rule
    ChallengeTemplate.CATEGORY_CAP -> R.string.challenge_cap_rule
}

private fun templateGlyph(t: ChallengeTemplate): DuoGlyph = when (t) {
    ChallengeTemplate.SAVE_DAILY -> DuoGlyph.WALLET
    ChallengeTemplate.NO_SPEND -> DuoGlyph.LOCK
    ChallengeTemplate.CATEGORY_CAP -> DuoGlyph.COFFEE
}

private fun lifecycleLabel(l: EnrollmentLifecycle): Int = when (l) {
    EnrollmentLifecycle.ACTIVE -> R.string.challenge_state_active
    EnrollmentLifecycle.PAUSED -> R.string.challenge_state_paused
    EnrollmentLifecycle.COMPLETED -> R.string.challenge_state_completed
    EnrollmentLifecycle.NOT_MET -> R.string.challenge_state_not_met
    EnrollmentLifecycle.UNVERIFIED -> R.string.challenge_state_unverified
    EnrollmentLifecycle.QUIT -> R.string.challenge_state_quit
}

private fun lifecycleTone(l: EnrollmentLifecycle): PillTone = when (l) {
    EnrollmentLifecycle.ACTIVE, EnrollmentLifecycle.COMPLETED -> PillTone.Success
    EnrollmentLifecycle.UNVERIFIED, EnrollmentLifecycle.NOT_MET -> PillTone.Pending
    else -> PillTone.Neutral
}

/** Thử thách tab: the three templates, then every enrolment (open ones first). */
@Composable
internal fun ChallengesTab(enrollments: List<EnrollmentView>?, onJoin: (ChallengeTemplate) -> Unit, onOpen: (String) -> Unit) {
    if (enrollments == null) return
    val open = enrollments.filter { it.isOpen }
    open.forEach { EnrollmentCard(it, onOpen) }
    SectionLabel(stringResource(R.string.challenge_catalogue), Modifier.fillMaxWidth())
    ChallengeTemplate.entries.forEach { template ->
        val joined = open.firstOrNull { it.snapshot.templateCode == template.code }
        GlassCard(modifier = Modifier.clickable(role = Role.Button) { if (joined != null) onOpen(joined.id) else onJoin(template) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(templateGlyph(template))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(templateTitle(template)), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.challenge_days_count, template.durationDays), style = MaterialTheme.typography.bodySmall, color = VocaColors.TextMuted)
                }
                if (joined != null) StatusPill(stringResource(R.string.challenge_joined), PillTone.Success)
            }
            Text(stringResource(templateRule(template)), style = MaterialTheme.typography.bodyMedium, color = VocaColors.TextSecondary)
        }
    }
    val past = enrollments.filter { !it.isOpen }
    if (past.isNotEmpty()) {
        SectionLabel(stringResource(R.string.challenge_past), Modifier.fillMaxWidth())
        past.forEach { EnrollmentCard(it, onOpen) }
    }
    Text(stringResource(R.string.challenge_no_money_note), style = MaterialTheme.typography.bodySmall, color = VocaColors.TextMuted)
}

@Composable
private fun EnrollmentCard(view: EnrollmentView, onOpen: (String) -> Unit) {
    val template = view.snapshot.template ?: return
    val e = view.evaluation
    GlassCard(modifier = Modifier.clickable(role = Role.Button) { onOpen(view.id) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(templateGlyph(template))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(templateTitle(template)), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.challenge_dates, formatDay(view.snapshot.start), formatDay(e.effectiveEnd)),
                    style = MaterialTheme.typography.bodySmall,
                    color = VocaColors.TextMuted,
                )
            }
            StatusPill(stringResource(lifecycleLabel(e.lifecycle)), lifecycleTone(e.lifecycle))
        }
        Text(summaryLine(view), style = MaterialTheme.typography.bodyMedium, color = VocaColors.TextSecondary)
    }
}

@Composable
private fun summaryLine(view: EnrollmentView): String {
    val e = view.evaluation
    return if (view.snapshot.template?.ruleType == RuleType.CATEGORY_SPEND_LIMIT) {
        stringResource(R.string.challenge_cap_progress, formatVnd(e.capSpentDong), formatVnd(view.snapshot.capDong ?: 0))
    } else {
        stringResource(R.string.challenge_streak, e.metDays, view.snapshot.durationDays, e.currentStreak, e.bestStreak)
    }
}

// ---------------------------------------------------------------------------------------------

@Composable
fun JoinChallengeRoute(viewModel: JoinChallengeViewModel, onJoined: (String) -> Unit, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.joinedId) { state.joinedId?.let(onJoined) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = Spacing.gutter, vertical = Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        GrowHeader(stringResource(templateTitle(state.template)), onBack)
        GlassCard {
            Text(stringResource(templateRule(state.template)), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(R.string.challenge_review_dates, formatDay(state.today), formatDay(state.end), state.template.durationDays),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        GlassCard {
            when (state.template.ruleType) {
                RuleType.DAILY_ALLOCATION -> {
                    MoneyField(state.targetText, R.string.challenge_daily_target) { v -> viewModel.onChange { it.copy(targetText = v) } }
                    Text(stringResource(R.string.challenge_link_goal), style = MaterialTheme.typography.labelMedium, color = VocaColors.TextMuted)
                    ChipRow {
                        FilterChip(selected = state.goalId == null, onClick = { viewModel.onChange { it.copy(goalId = null) } }, label = { Text(stringResource(R.string.challenge_all_goals)) })
                        state.goals.forEach { g ->
                            FilterChip(selected = state.goalId == g.id, onClick = { viewModel.onChange { it.copy(goalId = g.id) } }, label = { Text(g.name) })
                        }
                    }
                    Text(stringResource(R.string.challenge_save_daily_evidence), style = MaterialTheme.typography.bodySmall, color = VocaColors.TextMuted)
                }
                RuleType.NO_DISCRETIONARY_SPEND -> {
                    Text(stringResource(R.string.challenge_exclusions), style = MaterialTheme.typography.labelMedium, color = VocaColors.TextMuted)
                    ChipRow {
                        EditableItem.categoryOptions(EntryType.EXPENSE).filter { it != "UNCATEGORIZED" }.forEach { id ->
                            FilterChip(
                                selected = id in state.excluded,
                                onClick = { viewModel.onChange { s -> s.copy(excluded = if (id in s.excluded) s.excluded - id else s.excluded + id) } },
                                label = { Text(categoryLabel(id)) },
                            )
                        }
                    }
                    Text(stringResource(R.string.challenge_no_spend_evidence), style = MaterialTheme.typography.bodySmall, color = VocaColors.TextMuted)
                }
                RuleType.CATEGORY_SPEND_LIMIT -> {
                    MoneyField(state.capText, R.string.challenge_cap_amount) { v -> viewModel.onChange { it.copy(capText = v) } }
                    Text(stringResource(R.string.challenge_cap_category), style = MaterialTheme.typography.labelMedium, color = VocaColors.TextMuted)
                    ChipRow {
                        EditableItem.categoryOptions(EntryType.EXPENSE).filter { it != "UNCATEGORIZED" }.forEach { id ->
                            FilterChip(selected = state.capCategory == id, onClick = { viewModel.onChange { it.copy(capCategory = id) } }, label = { Text(categoryLabel(id)) })
                        }
                    }
                    Text(stringResource(R.string.challenge_cap_evidence), style = MaterialTheme.typography.bodySmall, color = VocaColors.TextMuted)
                }
            }
        }
        state.error?.let {
            Text(
                stringResource(
                    when (it) {
                        EnrollError.ALREADY_JOINED -> R.string.challenge_error_joined
                        EnrollError.GOAL_NOT_ACTIVE -> R.string.challenge_error_goal
                        EnrollError.INVALID_TARGET -> R.string.move_amount_error
                        EnrollError.NO_CATEGORY -> R.string.challenge_error_category
                    },
                ),
                style = MaterialTheme.typography.bodyLarge,
                color = VocaColors.Danger,
            )
        }
        if (state.failed) Text(stringResource(R.string.move_failed), style = MaterialTheme.typography.bodyLarge, color = VocaColors.Danger)
        NeonButton(text = stringResource(R.string.challenge_join), onClick = viewModel::onJoin, enabled = state.canJoin, modifier = Modifier.fillMaxWidth())
        Text(stringResource(R.string.challenge_no_money_note), style = MaterialTheme.typography.bodySmall, color = VocaColors.TextMuted)
    }
}

@Composable
private fun MoneyField(value: String, label: Int, onChange: (String) -> Unit) {
    val amount = com.vocamoney.domain.saving.GoalRules.parseAmount(value)
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(24)) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(label)) },
        singleLine = true,
        isError = value.isNotBlank() && amount == null,
        textStyle = MaterialTheme.typography.titleLarge,
        supportingText = { Text(amount?.format() ?: "") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        shape = RoundedCornerShape(16.dp),
    )
}

// ---------------------------------------------------------------------------------------------

@Composable
fun ChallengeDetailRoute(view: EnrollmentView?, loading: Boolean, actions: ChallengeActionsViewModel, onBack: () -> Unit) {
    val busy by actions.busy.collectAsStateWithLifecycle()
    val failed by actions.failed.collectAsStateWithLifecycle()
    var confirmQuit by rememberSaveable { mutableStateOf(false) }
    if (confirmQuit) {
        AlertDialog(
            onDismissRequest = { confirmQuit = false },
            title = { Text(stringResource(R.string.challenge_quit_title)) },
            text = { Text(stringResource(R.string.challenge_quit_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmQuit = false
                    actions.quit()
                }) { Text(stringResource(R.string.challenge_quit), color = VocaColors.Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmQuit = false }) { Text(stringResource(R.string.goal_cancel)) } },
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
        val template = view?.snapshot?.template
        GrowHeader(template?.let { stringResource(templateTitle(it)) } ?: stringResource(R.string.grow_tab_challenges), onBack)
        if (loading) return@Column
        if (view == null || template == null) {
            Text(stringResource(R.string.challenge_missing), style = MaterialTheme.typography.bodyLarge, color = VocaColors.TextSecondary)
            return@Column
        }
        val e = view.evaluation
        val today = actions.today()
        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.challenge_dates, formatDay(view.snapshot.start), formatDay(e.effectiveEnd)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = VocaColors.TextSecondary,
                    modifier = Modifier.weight(1f),
                )
                StatusPill(stringResource(lifecycleLabel(e.lifecycle)), lifecycleTone(e.lifecycle))
            }
            Text(summaryLine(view), style = MaterialTheme.typography.titleMedium)
            when (template.ruleType) {
                RuleType.DAILY_ALLOCATION -> Text(
                    stringResource(
                        R.string.challenge_target_line,
                        formatVnd(view.snapshot.dailyTargetDong ?: 0),
                        view.goalName ?: stringResource(R.string.challenge_all_goals),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = VocaColors.TextSecondary,
                )
                RuleType.CATEGORY_SPEND_LIMIT -> {
                    Text(
                        view.snapshot.categoryIds.joinToString { categoryLabel(it) },
                        style = MaterialTheme.typography.bodyMedium,
                        color = VocaColors.TextSecondary,
                    )
                    when (e.capRisk) {
                        CapRisk.OVER -> Text(stringResource(R.string.challenge_cap_over), style = MaterialTheme.typography.bodyMedium, color = VocaColors.Danger)
                        CapRisk.NEAR -> Text(stringResource(R.string.challenge_cap_near), style = MaterialTheme.typography.bodyMedium, color = VocaColors.Pending)
                        CapRisk.NONE -> Unit
                    }
                    if (e.uncategorizedCount > 0) {
                        Text(stringResource(R.string.challenge_uncategorized, e.uncategorizedCount), style = MaterialTheme.typography.bodyMedium, color = VocaColors.Pending)
                    }
                }
                RuleType.NO_DISCRETIONARY_SPEND -> Text(
                    stringResource(R.string.challenge_excluded_line, view.snapshot.excludedCategoryIds.joinToString { categoryLabel(it) }.ifEmpty { "—" }),
                    style = MaterialTheme.typography.bodyMedium,
                    color = VocaColors.TextSecondary,
                )
            }
            if (view.missingCategories.isNotEmpty()) {
                Text(stringResource(R.string.challenge_category_missing), style = MaterialTheme.typography.bodyMedium, color = VocaColors.Pending)
            }
        }

        // AC28: the linked goal was paused or archived.
        if (template.ruleType == RuleType.DAILY_ALLOCATION && view.isOpen && view.goalLifecycle != null && view.goalLifecycle != GoalLifecycle.ACTIVE) {
            GlassCard {
                Text(stringResource(R.string.challenge_goal_paused, view.goalName.orEmpty()), style = MaterialTheme.typography.bodyMedium, color = VocaColors.Pending)
                Row {
                    if (e.lifecycle == EnrollmentLifecycle.ACTIVE) TextButton(onClick = actions::pause, enabled = !busy) { Text(stringResource(R.string.challenge_pause)) }
                    TextButton(onClick = actions::unlinkGoal, enabled = !busy) { Text(stringResource(R.string.challenge_unlink)) }
                }
            }
        }

        SectionLabel(stringResource(R.string.challenge_days), Modifier.fillMaxWidth())
        DayGrid(e.days, today, view.isOpen || e.lifecycle == EnrollmentLifecycle.UNVERIFIED) { day ->
            if (template.ruleType == RuleType.NO_DISCRETIONARY_SPEND && e.canAttest && day.date.isBefore(today) &&
                (day.state == DayState.UNVERIFIED || (day.state == DayState.MET && day.attested))
            ) {
                actions.attest(day.date, !day.attested)
            }
        }
        Legend(template.ruleType)
        if (template.ruleType == RuleType.NO_DISCRETIONARY_SPEND && e.canAttest) {
            Text(stringResource(R.string.challenge_attest_hint), style = MaterialTheme.typography.bodySmall, color = VocaColors.TextMuted)
        }
        if (template.ruleType == RuleType.CATEGORY_SPEND_LIMIT && !today.isBefore(e.effectiveEnd) && e.canAttest && !e.coverageConfirmed &&
            e.lifecycle != EnrollmentLifecycle.QUIT
        ) {
            NeonButton(
                text = stringResource(R.string.challenge_confirm_coverage),
                onClick = { actions.attest(e.effectiveEnd, true) },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (failed) Text(stringResource(R.string.move_failed), style = MaterialTheme.typography.bodyLarge, color = VocaColors.Danger)

        if (view.isOpen) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                if (e.lifecycle == EnrollmentLifecycle.PAUSED) {
                    TextButton(onClick = actions::resume, enabled = !busy) { Text(stringResource(R.string.challenge_resume)) }
                } else {
                    TextButton(onClick = actions::pause, enabled = !busy) { Text(stringResource(R.string.challenge_pause)) }
                }
                TextButton(onClick = { confirmQuit = true }, enabled = !busy) { Text(stringResource(R.string.challenge_quit), color = VocaColors.Danger) }
            }
            Text(stringResource(R.string.challenge_pause_note), style = MaterialTheme.typography.bodySmall, color = VocaColors.TextMuted)
        }
        Text(stringResource(R.string.challenge_no_money_note), style = MaterialTheme.typography.bodySmall, color = VocaColors.TextMuted)
    }
}

private fun dayColor(state: DayState): Color = when (state) {
    DayState.MET -> VocaColors.BrandGreen
    DayState.NOT_MET -> VocaColors.Danger
    DayState.UNVERIFIED -> VocaColors.Pending
    DayState.PAUSED -> VocaColors.Surface2
    DayState.PENDING -> Color.Transparent
}

private fun dayStateLabel(state: DayState): Int = when (state) {
    DayState.MET -> R.string.day_met
    DayState.NOT_MET -> R.string.day_not_met
    DayState.UNVERIFIED -> R.string.day_unverified
    DayState.PAUSED -> R.string.day_paused
    DayState.PENDING -> R.string.day_pending
}

/** Seven days per row. Each cell has a text description, not only colour (spec §2). */
@Composable
private fun DayGrid(days: List<DayResult>, today: LocalDate, interactive: Boolean, onTap: (DayResult) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        days.chunked(7).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                week.forEach { day ->
                    val label = stringResource(dayStateLabel(day.state))
                    val description = "${formatDay(day.date)}: $label"
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(dayColor(day.state).copy(alpha = if (day.state == DayState.PENDING) 0f else 0.85f))
                            .border(if (day.date == today) 2.dp else 1.dp, if (day.date == today) VocaColors.TextPrimary else VocaColors.BorderSubtle, RoundedCornerShape(10.dp))
                            .clickable(enabled = interactive, role = Role.Button) { onTap(day) }
                            .semantics { contentDescription = description },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            day.date.dayOfMonth.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (day.state == DayState.MET) VocaColors.OnGreen else VocaColors.TextPrimary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun Legend(ruleType: RuleType) {
    val states = buildList {
        add(DayState.MET)
        add(DayState.NOT_MET)
        if (ruleType == RuleType.NO_DISCRETIONARY_SPEND) add(DayState.UNVERIFIED)
        add(DayState.PAUSED)
        add(DayState.PENDING)
    }
    ChipRow {
        states.forEach { s ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .width(12.dp)
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(3.dp))
                        .background(dayColor(s).copy(alpha = if (s == DayState.PENDING) 0f else 0.85f))
                        .border(1.dp, VocaColors.BorderSubtle, RoundedCornerShape(3.dp)),
                )
                Spacer(Modifier.width(4.dp))
                Text(stringResource(dayStateLabel(s)), style = MaterialTheme.typography.labelSmall, color = VocaColors.TextSecondary)
            }
        }
    }
}
