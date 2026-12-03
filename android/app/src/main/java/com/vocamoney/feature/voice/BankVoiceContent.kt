package com.vocamoney.feature.voice

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.vocamoney.R
import com.vocamoney.core.designsystem.DuoGlyph
import com.vocamoney.core.designsystem.DuoIcon
import com.vocamoney.core.designsystem.GlassCard
import com.vocamoney.core.designsystem.NeonButton
import com.vocamoney.core.designsystem.Spacing
import com.vocamoney.core.designsystem.VocaColors
import com.vocamoney.core.designsystem.formatVnd
import com.vocamoney.domain.bank.AllocationCheck
import com.vocamoney.domain.bank.BankCandidate
import com.vocamoney.domain.bank.BankDirection
import com.vocamoney.domain.ledger.HistoryGrouping
import com.vocamoney.domain.parser.ParseContext
import java.time.ZoneId

private val Zone: ZoneId = ZoneId.of(ParseContext.DEFAULT_ZONE)

private fun signed(amount: Long, direction: BankDirection): String = when (direction) {
    BankDirection.INFLOW -> "+" + formatVnd(amount)
    BankDirection.OUTFLOW -> "−" + formatVnd(amount)
    BankDirection.UNKNOWN -> formatVnd(amount)
}

private fun describe(amount: Long?, direction: BankDirection, counterparty: String?, atUtc: Long): String =
    listOfNotNull(
        amount?.let { signed(it, direction) },
        counterparty,
        HistoryGrouping.timeLabel(atUtc, Zone),
    ).joinToString(" · ")

/** UF-03: the screen was opened from the inbox for one transaction. */
@Composable
internal fun BankContextHeader(attachment: BankAttachment?, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.IconButton(onClick = onBack) {
            DuoIcon(DuoGlyph.BACK, contentDescription = stringResource(R.string.grow_back), modifier = Modifier.size(24.dp))
        }
        Text(
            text = attachment?.let {
                stringResource(R.string.voice_bank_context, describe(it.amountDong, it.direction, it.counterparty, it.atUtc))
            } ?: stringResource(R.string.voice_bank_gone),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
    }
    if (attachment != null) {
        Text(stringResource(R.string.voice_bank_context_hint), style = MaterialTheme.typography.bodyMedium, color = VocaColors.TextSecondary)
    }
}

/** In the preview: which payment, any conflict, and whether the rows add up (BR-05, BNK-07). */
@Composable
internal fun BankPreviewPanel(
    state: VoiceUiState.Preview,
    canUnlink: Boolean,
    onAcceptRemainder: (Boolean) -> Unit,
    onUnlink: () -> Unit,
) {
    val bank = state.bank ?: return
    GlassCard(modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        Text(
            stringResource(R.string.preview_bank_linked, describe(bank.amountDong, bank.direction, bank.counterparty, bank.atUtc)),
            style = MaterialTheme.typography.titleSmall,
        )
        bank.spokenDong?.let {
            Text(
                stringResource(R.string.preview_bank_conflict, formatVnd(it), formatVnd(bank.amountDong)),
                style = MaterialTheme.typography.bodyMedium,
                color = VocaColors.Pending,
            )
        }
        when (val check = state.allocation) {
            is AllocationCheck.Unallocated -> {
                Text(stringResource(R.string.preview_bank_remainder, formatVnd(check.remainingDong)), color = VocaColors.Pending)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Checkbox) { onAcceptRemainder(!state.acceptRemainder) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = state.acceptRemainder, onCheckedChange = null)
                    Text(stringResource(R.string.preview_bank_accept_remainder), style = MaterialTheme.typography.bodyMedium)
                }
            }
            is AllocationCheck.Exceeds ->
                Text(stringResource(R.string.preview_bank_exceeds, formatVnd(check.overDong)), color = VocaColors.Danger)
            else -> Unit
        }
        if (state.bankRefused != null) {
            Text(stringResource(R.string.preview_bank_refused), color = VocaColors.Danger)
        }
        if (canUnlink) {
            TextButton(onClick = onUnlink, enabled = !state.saving) {
                Text(stringResource(R.string.preview_bank_unlink), color = VocaColors.TextSecondary)
            }
        }
    }
}

/** BR-07: several payments fit; nothing is linked until the user picks. */
@Composable
internal fun BankChooseContent(state: VoiceUiState.BankChoose, onChoice: (String?) -> Unit, onCancel: () -> Unit) {
    Text(stringResource(R.string.voice_heard, state.preview.origin.transcript), style = MaterialTheme.typography.bodyLarge, color = VocaColors.TextSecondary)
    Text(stringResource(R.string.voice_bank_choose_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        state.candidates.forEach { c: BankCandidate ->
            GlassCard(modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { onChoice(c.id) }) {
                Text(describe(c.amountDong, c.direction, null, c.atUtc), style = MaterialTheme.typography.titleMedium)
                Text(
                    HistoryGrouping.dayLabel(
                        java.time.Instant.ofEpochMilli(c.atUtc).atZone(Zone).toLocalDate(),
                        java.time.LocalDate.now(Zone),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = VocaColors.TextMuted,
                )
            }
        }
    }
    TextButton(onClick = { onChoice(null) }) { Text(stringResource(R.string.voice_bank_choose_none), color = VocaColors.TextSecondary) }
    TextButton(onClick = onCancel) { Text(stringResource(R.string.preview_cancel), color = VocaColors.TextSecondary) }
}

/** "Vừa chuyển khoản" but nothing fits: say so, link nothing (BNK-06). */
@Composable
internal fun BankNoMatchContent(state: VoiceUiState.BankNoMatch, onSavePlain: () -> Unit, onCancel: () -> Unit) {
    val total = state.preview.total
    GlassCard(modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        Text(stringResource(R.string.voice_heard, state.preview.origin.transcript), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.voice_bank_no_match, total?.let(::formatVnd).orEmpty()),
            style = MaterialTheme.typography.bodyLarge,
            color = VocaColors.Pending,
        )
    }
    NeonButton(text = stringResource(R.string.voice_bank_save_plain), onClick = onSavePlain, modifier = Modifier.fillMaxWidth().padding(top = Spacing.s))
    TextButton(onClick = onCancel) { Text(stringResource(R.string.preview_cancel), color = VocaColors.TextSecondary) }
}
