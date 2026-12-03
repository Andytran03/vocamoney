package com.vocamoney.feature.grow

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vocamoney.R
import com.vocamoney.core.designsystem.DuoGlyph
import com.vocamoney.core.designsystem.DuoIcon
import com.vocamoney.core.designsystem.EmptyHalo
import com.vocamoney.core.designsystem.GlassCard
import com.vocamoney.core.designsystem.IconBadge
import com.vocamoney.core.designsystem.NeonButton
import com.vocamoney.core.designsystem.SectionLabel
import com.vocamoney.core.designsystem.Spacing
import com.vocamoney.core.designsystem.VocaColors
import com.vocamoney.core.designsystem.VocaType
import com.vocamoney.core.designsystem.formatVnd
import com.vocamoney.data.saving.GoalSummary
import com.vocamoney.data.saving.SavingRepository
import com.vocamoney.domain.saving.GoalLifecycle
import java.time.LocalDate

/** Header row with a back arrow, used by every Tích lũy screen. */
@Composable
internal fun GrowHeader(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            DuoIcon(DuoGlyph.BACK, contentDescription = stringResource(R.string.grow_back), modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(Spacing.s))
        Text(title, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
    }
}

/**
 * Tích lũy overview, nested under Tổng quan (spec v2.1 §2). [goals] is null while loading.
 * The Thử thách tab lists the three templates and the user's challenges (S3).
 */
@Composable
fun GrowScreen(
    goals: List<GoalSummary>?,
    today: LocalDate,
    onBack: () -> Unit,
    onCreate: () -> Unit,
    onOpenGoal: (String) -> Unit,
    enrollments: List<com.vocamoney.data.challenge.EnrollmentView>? = emptyList(),
    onJoinChallenge: (com.vocamoney.domain.challenge.ChallengeTemplate) -> Unit = {},
    onOpenChallenge: (String) -> Unit = {},
    initialTab: Int = 0,
) {
    var tab by rememberSaveable { mutableIntStateOf(initialTab) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = Spacing.gutter, vertical = Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        GrowHeader(stringResource(R.string.grow_title), onBack)
        if (goals == null) return@Column

        GlassCard {
            Text(stringResource(R.string.grow_total_label), style = MaterialTheme.typography.bodyLarge, color = VocaColors.TextSecondary)
            Text(formatVnd(SavingRepository.totalEarmarked(goals)), style = VocaType.AmountXl)
            Text(stringResource(R.string.grow_total_note), style = MaterialTheme.typography.bodySmall, color = VocaColors.TextMuted)
        }

        TabRow(selectedTabIndex = tab, containerColor = Color.Transparent, contentColor = VocaColors.BrandGreen) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(stringResource(R.string.grow_tab_goals)) })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(stringResource(R.string.grow_tab_challenges)) })
        }

        if (tab == 1) {
            ChallengesTab(enrollments, onJoinChallenge, onOpenChallenge)
            return@Column
        }

        val (archived, open) = goals.partition { it.goal.lifecycle == GoalLifecycle.ARCHIVED }
        if (open.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = Spacing.l),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                EmptyHalo(DuoGlyph.WALLET)
                Text(stringResource(R.string.grow_empty_title), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
                Text(
                    stringResource(R.string.grow_empty_hint),
                    style = MaterialTheme.typography.bodyLarge,
                    color = VocaColors.TextSecondary,
                    textAlign = TextAlign.Center,
                )
            }
        }
        sortGoals(open).forEach { GoalCard(it, today, onOpenGoal) }
        NeonButton(text = stringResource(R.string.grow_create), onClick = onCreate, modifier = Modifier.fillMaxWidth().padding(top = Spacing.s))
        if (archived.isNotEmpty()) {
            SectionLabel(stringResource(R.string.grow_archived), Modifier.fillMaxWidth())
            archived.forEach { GoalCard(it, today, onOpenGoal) }
        }
    }
}

/** High priority first, then the newest. Used by the list and the Tổng quan card. */
fun sortGoals(goals: List<GoalSummary>): List<GoalSummary> =
    goals.sortedWith(compareBy<GoalSummary> { it.goal.priority.ordinal }.thenByDescending { it.goal.createdAtUtc })

@Composable
internal fun GoalCard(summary: GoalSummary, today: LocalDate, onOpenGoal: (String) -> Unit) {
    val goal = summary.goal
    val progress = SavingRepository.progress(summary, today)
    GlassCard(modifier = Modifier.clickable(role = Role.Button) { onOpenGoal(goal.id) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(goalGlyph(goal.iconKey))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(goal.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    goal.deadline?.let { stringResource(R.string.goal_deadline, formatDay(it)) } ?: stringResource(R.string.goal_no_deadline),
                    style = MaterialTheme.typography.bodySmall,
                    color = VocaColors.TextMuted,
                )
            }
            GoalStatePill(goal, progress)
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                stringResource(R.string.goal_progress, signedVnd(progress.netDong), formatVnd(goal.targetDong)),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            Text("${progress.percent}%", style = MaterialTheme.typography.bodyMedium, color = VocaColors.TextSecondary)
        }
        GoalProgressBar(progress)
    }
}
