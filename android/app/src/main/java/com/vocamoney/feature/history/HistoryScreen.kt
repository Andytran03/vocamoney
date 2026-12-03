package com.vocamoney.feature.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.vocamoney.R
import com.vocamoney.core.designsystem.DuoGlyph
import com.vocamoney.core.designsystem.EmptyHalo
import com.vocamoney.core.designsystem.GlassCard
import com.vocamoney.core.designsystem.ListRow
import com.vocamoney.core.designsystem.NeonButton
import com.vocamoney.core.designsystem.SectionLabel
import com.vocamoney.core.designsystem.SectionScreen
import com.vocamoney.core.designsystem.Spacing
import com.vocamoney.core.designsystem.VocaColors
import com.vocamoney.core.designsystem.categoryGlyph
import com.vocamoney.core.designsystem.categoryLabel
import com.vocamoney.core.designsystem.formatVnd
import com.vocamoney.domain.ledger.HistoryGrouping
import com.vocamoney.domain.ledger.HistoryLine
import com.vocamoney.domain.model.EntrySource
import com.vocamoney.domain.model.EntryType
import com.vocamoney.domain.parser.ParseContext
import java.time.ZoneId

private val DisplayZone: ZoneId = ZoneId.of(ParseContext.DEFAULT_ZONE)

/**
 * S08: confirmed entries grouped by day, newest first. [lines] is null while the database loads.
 * Search, filters, edit and delete arrive in slice L4.
 */
@Composable
fun HistoryScreen(
    lines: List<HistoryLine>?,
    onStartVoice: () -> Unit,
    onOpenEntry: (String) -> Unit = {},
    deletedCount: Int? = null,
    onUndoDelete: () -> Unit = {},
    onDismissDelete: () -> Unit = {},
) {
    SectionScreen(title = stringResource(R.string.history_title)) {
        if (deletedCount != null) {
            UndoBanner(deletedCount, onUndoDelete, onDismissDelete)
        }
        when {
            lines == null -> Unit
            lines.isEmpty() -> EmptyHistory(onStartVoice)
            else -> HistoryList(lines, onOpenEntry)
        }
    }
}

/** "Đã xóa 1 khoản. Hoàn tác" after a delete (LED-03). */
@Composable
private fun UndoBanner(count: Int, onUndo: () -> Unit, onDismiss: () -> Unit) {
    GlassCard(modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.history_deleted, count),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onUndo) {
                Text(stringResource(R.string.history_undo), style = MaterialTheme.typography.labelLarge, color = VocaColors.BrandGreen)
            }
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.history_dismiss), style = MaterialTheme.typography.labelLarge, color = VocaColors.TextSecondary)
            }
        }
    }
}

@Composable
private fun HistoryList(lines: List<HistoryLine>, onOpenEntry: (String) -> Unit) {
    val groups = remember(lines) { HistoryGrouping.groupByDay(lines, System.currentTimeMillis(), DisplayZone) }
    val voice = stringResource(R.string.history_source_voice)
    val typed = stringResource(R.string.history_source_typed)
    groups.forEach { group ->
        SectionLabel(group.label, Modifier.fillMaxWidth())
        GlassCard(contentPadding = PaddingValues(vertical = Spacing.xs), modifier = Modifier.fillMaxWidth()) {
            group.lines.forEachIndexed { index, line ->
                if (index > 0) HorizontalDivider(color = VocaColors.BorderSubtle)
                val income = line.type == EntryType.INCOME
                val source = if (line.source == EntrySource.VOICE) voice else typed
                ListRow(
                    modifier = Modifier.clickable(role = Role.Button) { onOpenEntry(line.id) },
                    glyph = categoryGlyph(line.categoryId),
                    title = line.description,
                    subtitle = "${categoryLabel(line.categoryId)} · ${HistoryGrouping.timeLabel(line.occurredAtUtc, DisplayZone)} · $source",
                    trailing = {
                        Text(
                            text = (if (income) "+" else "−") + formatVnd(line.amountDong),
                            style = MaterialTheme.typography.titleMedium,
                            color = if (income) VocaColors.BrandGreen else VocaColors.TextPrimary,
                        )
                    },
                )
            }
        }
    }
    Text(
        stringResource(R.string.history_filters_later),
        style = MaterialTheme.typography.bodyMedium,
        color = VocaColors.TextMuted,
        modifier = Modifier.padding(top = Spacing.m),
    )
}

@Composable
private fun EmptyHistory(onStartVoice: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        EmptyHalo(DuoGlyph.INBOX)
        Spacer(Modifier.height(Spacing.s))
        Text(stringResource(R.string.history_empty), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(
            stringResource(R.string.history_empty_hint),
            style = MaterialTheme.typography.bodyLarge,
            color = VocaColors.TextSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Spacing.s))
        NeonButton(text = stringResource(R.string.history_first_entry), onClick = onStartVoice)
    }
}
