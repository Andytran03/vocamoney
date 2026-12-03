package com.vocamoney.feature.history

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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vocamoney.R
import com.vocamoney.core.designsystem.DuoGlyph
import com.vocamoney.core.designsystem.DuoIcon
import com.vocamoney.core.designsystem.GlassCard
import com.vocamoney.core.designsystem.NeonButton
import com.vocamoney.core.designsystem.SectionLabel
import com.vocamoney.core.designsystem.Spacing
import com.vocamoney.core.designsystem.VocaColors
import com.vocamoney.domain.ledger.HistoryGrouping
import com.vocamoney.domain.model.EntrySource
import com.vocamoney.domain.parser.ParseContext
import com.vocamoney.feature.voice.ItemEditor
import java.time.Instant
import java.time.ZoneId

private val DetailZone: ZoneId = ZoneId.of(ParseContext.DEFAULT_ZONE)

@Composable
fun EntryDetailRoute(viewModel: EntryDetailViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // After a delete, go back to history, which shows "Hoàn tác".
    LaunchedEffect(state.deleted) {
        if (state.deleted) onBack()
    }
    EntryDetailScreen(state, viewModel::onChange, viewModel::onSave, viewModel::onDelete, onBack)
}

@Composable
fun EntryDetailScreen(
    state: EntryDetailState,
    onChange: (com.vocamoney.domain.ledger.EditableItem) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = Spacing.gutter, vertical = Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                DuoIcon(DuoGlyph.BACK, contentDescription = stringResource(R.string.entry_back), modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(Spacing.s))
            Text(
                stringResource(R.string.entry_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
        }

        val detail = state.detail
        val edit = state.edit
        if (state.loading) return@Column
        if (detail == null || edit == null) {
            Text(stringResource(R.string.entry_missing), style = MaterialTheme.typography.bodyLarge, color = VocaColors.TextSecondary)
            return@Column
        }

        GlassCard {
            val source = when (detail.line.source) {
                EntrySource.VOICE -> R.string.entry_source_voice
                EntrySource.MANUAL -> if (detail.transcript != null) R.string.entry_source_typed else R.string.entry_source_manual
                EntrySource.BANK -> R.string.entry_source_bank
            }
            Text(stringResource(source), style = MaterialTheme.typography.titleMedium)
            detail.transcript?.let {
                Text(stringResource(R.string.entry_transcript, it), style = MaterialTheme.typography.bodyLarge, color = VocaColors.TextSecondary)
            }
            Text(
                dateTime(detail.line.occurredAtUtc),
                style = MaterialTheme.typography.bodyMedium,
                color = VocaColors.TextMuted,
            )
        }

        ItemEditor(
            index = 0,
            item = edit,
            removable = false,
            enabled = !state.busy,
            onChange = onChange,
            onRemove = {},
            title = stringResource(R.string.entry_editor_title),
        )

        if (state.savedMessage) {
            Text(
                stringResource(R.string.entry_saved),
                style = MaterialTheme.typography.bodyLarge,
                color = VocaColors.BrandGreen,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (state.failed) {
            Text(
                stringResource(R.string.preview_save_failed),
                style = MaterialTheme.typography.bodyLarge,
                color = VocaColors.Danger,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
            )
        }
        NeonButton(
            text = stringResource(R.string.entry_save),
            onClick = onSave,
            enabled = state.canSave,
            modifier = Modifier.fillMaxWidth(),
        )
        TextButton(onClick = onDelete, enabled = !state.busy, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            DuoIcon(DuoGlyph.TRASH, contentDescription = null, color = VocaColors.Danger, accent = VocaColors.Danger, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(Spacing.s))
            Text(stringResource(R.string.entry_delete), style = MaterialTheme.typography.labelLarge, color = VocaColors.Danger)
        }

        if (detail.changes.isNotEmpty()) {
            SectionLabel(stringResource(R.string.entry_changes), Modifier.fillMaxWidth())
            GlassCard {
                detail.changes.forEach { change ->
                    Column {
                        Text(change.summary, style = MaterialTheme.typography.bodyLarge)
                        Text(dateTime(change.atUtc), style = MaterialTheme.typography.bodySmall, color = VocaColors.TextMuted)
                    }
                }
            }
        }
    }
}

private fun dateTime(utcMillis: Long): String {
    val day = HistoryGrouping.dayLabel(
        Instant.ofEpochMilli(utcMillis).atZone(DetailZone).toLocalDate(),
        Instant.ofEpochMilli(System.currentTimeMillis()).atZone(DetailZone).toLocalDate(),
    )
    return "$day, ${HistoryGrouping.timeLabel(utcMillis, DetailZone)}"
}
