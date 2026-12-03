package com.vocamoney.feature.bank

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vocamoney.R
import com.vocamoney.core.designsystem.DuoIcon
import com.vocamoney.core.designsystem.GlassCard
import com.vocamoney.core.designsystem.NeonButton
import com.vocamoney.core.designsystem.PillTone
import com.vocamoney.core.designsystem.SectionLabel
import com.vocamoney.core.designsystem.Spacing
import com.vocamoney.core.designsystem.StatusPill
import com.vocamoney.core.designsystem.VocaColors
import com.vocamoney.core.designsystem.categoryGlyph
import com.vocamoney.core.designsystem.categoryLabel
import com.vocamoney.core.designsystem.formatVnd
import com.vocamoney.data.bank.BankRepository
import com.vocamoney.data.local.entity.BankTransactionEntity
import com.vocamoney.domain.bank.BankDirection
import com.vocamoney.domain.bank.BankTxStatus
import com.vocamoney.domain.bank.IgnoreReason
import com.vocamoney.domain.ledger.EditableItem
import com.vocamoney.domain.ledger.HistoryGrouping
import com.vocamoney.domain.model.EntryType
import com.vocamoney.domain.parser.ParseContext
import com.vocamoney.feature.grow.GrowHeader
import java.time.ZoneId

private val Zone: ZoneId = ZoneId.of(ParseContext.DEFAULT_ZONE)

/** Categories offered first by touch; "Khác" opens the full list. */
private val QUICK_EXPENSE = listOf("FOOD_LUNCH", "FOOD_COFFEE", "FOOD_GROCERIES", "TRANSPORT_FUEL", "SHOPPING_OTHER")

@Composable
fun BankInboxRoute(viewModel: BankInboxViewModel, onSpeak: (String) -> Unit, onBack: () -> Unit) {
    val pending by viewModel.pending.collectAsStateWithLifecycle()
    val handled by viewModel.handled.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    var openId by rememberSaveable { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = Spacing.gutter, vertical = Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        GrowHeader(stringResource(R.string.bank_inbox_title), onBack)
        Text(stringResource(R.string.bank_inbox_intro), style = MaterialTheme.typography.bodyMedium, color = VocaColors.TextSecondary)

        if (viewModel.simulatorAvailable) {
            TextButton(onClick = { viewModel.simulate() }, enabled = !busy) {
                Text(stringResource(R.string.bank_simulate), color = VocaColors.BrandGreen, style = MaterialTheme.typography.labelLarge)
            }
        }
        message?.let { m ->
            Text(
                text = messageText(m),
                style = MaterialTheme.typography.bodyMedium,
                color = if (m == InboxMessage.Failed) VocaColors.Danger else VocaColors.BrandGreen,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }

        val list = pending
        when {
            list == null -> Unit
            list.isEmpty() -> GlassCard {
                Text(stringResource(R.string.bank_inbox_empty), style = MaterialTheme.typography.bodyLarge, color = VocaColors.TextSecondary)
            }
            else -> list.forEach { tx ->
                PendingCard(
                    tx = tx,
                    expanded = openId == tx.id,
                    busy = busy,
                    onToggle = { openId = if (openId == tx.id) null else tx.id },
                    onCategory = { id, type -> viewModel.categorize(tx, id, type) },
                    onSpeak = { onSpeak(tx.id) },
                    onTransfer = { viewModel.markTransfer(tx) },
                    onIgnore = { viewModel.ignore(tx) },
                )
            }
        }

        if (handled.isNotEmpty()) {
            SectionLabel(stringResource(R.string.bank_handled), Modifier.padding(top = Spacing.m))
            handled.forEach { tx ->
                Row(Modifier.fillMaxWidth().padding(vertical = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(amountText(tx), style = MaterialTheme.typography.titleSmall)
                        Text(
                            listOfNotNull(tx.counterparty, statusText(tx.status)).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = VocaColors.TextMuted,
                        )
                    }
                    if (tx.status == BankTxStatus.IGNORED) {
                        TextButton(onClick = { viewModel.restore(tx) }, enabled = !busy) {
                            Text(stringResource(R.string.bank_restore), color = VocaColors.BrandGreen)
                        }
                    }
                }
            }
        }
        Text(stringResource(R.string.bank_inbox_footer), style = MaterialTheme.typography.bodySmall, color = VocaColors.TextMuted)
    }
}

@Composable
private fun PendingCard(
    tx: BankTransactionEntity,
    expanded: Boolean,
    busy: Boolean,
    onToggle: () -> Unit,
    onCategory: (String, EntryType?) -> Unit,
    onSpeak: () -> Unit,
    onTransfer: () -> Unit,
    onIgnore: () -> Unit,
) {
    var chosenType by rememberSaveable(tx.id) { mutableStateOf<EntryType?>(null) }
    var showAll by rememberSaveable(tx.id) { mutableStateOf(false) }
    GlassCard(modifier = Modifier.clickable(role = Role.Button, onClick = onToggle)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(amountText(tx), style = MaterialTheme.typography.titleLarge, color = if (tx.direction == BankDirection.INFLOW) VocaColors.BrandGreen else VocaColors.TextPrimary)
                Text(
                    listOfNotNull(tx.counterparty, whenText(tx)).joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = VocaColors.TextSecondary,
                )
            }
            StatusPill(stringResource(R.string.bank_pending_pill), PillTone.Pending)
        }
        if (tx.occurredAtUtc == null) {
            Text(stringResource(R.string.bank_no_time), style = MaterialTheme.typography.bodySmall, color = VocaColors.TextMuted)
        }
        if (!expanded) return@GlassCard

        if (tx.amountVnd == null) {
            Text(stringResource(R.string.bank_no_amount), style = MaterialTheme.typography.bodyMedium, color = VocaColors.TextSecondary)
            TextButton(onClick = onIgnore, enabled = !busy) { Text(stringResource(R.string.bank_ignore), color = VocaColors.TextSecondary) }
            return@GlassCard
        }
        // The bank did not say in or out: the user says it, nothing is guessed.
        val type = when (tx.direction) {
            BankDirection.OUTFLOW -> EntryType.EXPENSE
            BankDirection.INFLOW -> EntryType.INCOME
            BankDirection.UNKNOWN -> chosenType
        }
        if (tx.direction == BankDirection.UNKNOWN) {
            Text(stringResource(R.string.bank_direction_ask), style = MaterialTheme.typography.labelMedium, color = VocaColors.TextMuted)
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                FilterChip(selected = chosenType == EntryType.EXPENSE, onClick = { chosenType = EntryType.EXPENSE }, label = { Text(stringResource(R.string.bank_direction_out)) })
                FilterChip(selected = chosenType == EntryType.INCOME, onClick = { chosenType = EntryType.INCOME }, label = { Text(stringResource(R.string.bank_direction_in)) })
            }
        }
        if (tx.direction != BankDirection.UNKNOWN) {
            NeonButton(
                text = stringResource(R.string.bank_speak),
                onClick = onSpeak,
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().padding(top = Spacing.s),
            )
        }
        if (type != null) {
            Text(stringResource(R.string.bank_pick_category), style = MaterialTheme.typography.labelMedium, color = VocaColors.TextMuted)
            val options = EditableItem.categoryOptions(type)
            val shown = if (showAll || type == EntryType.INCOME) options else QUICK_EXPENSE.filter { it in options }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                shown.forEach { id ->
                    FilterChip(
                        selected = false,
                        onClick = { onCategory(id, type) },
                        enabled = !busy,
                        label = { Text(categoryLabel(id)) },
                        leadingIcon = { DuoIcon(categoryGlyph(id), contentDescription = null, modifier = Modifier.size(18.dp)) },
                    )
                }
                if (!showAll && type == EntryType.EXPENSE) {
                    FilterChip(selected = false, onClick = { showAll = true }, label = { Text(stringResource(R.string.bank_more_categories)) })
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            TextButton(onClick = onTransfer, enabled = !busy) { Text(stringResource(R.string.bank_transfer), color = VocaColors.TextSecondary) }
            TextButton(onClick = onIgnore, enabled = !busy) { Text(stringResource(R.string.bank_ignore), color = VocaColors.TextSecondary) }
        }
    }
}

@Composable
private fun amountText(tx: BankTransactionEntity): String {
    val amount = tx.amountVnd ?: return stringResource(R.string.bank_amount_unknown)
    return when (tx.direction) {
        BankDirection.OUTFLOW -> "−" + formatVnd(amount)
        BankDirection.INFLOW -> "+" + formatVnd(amount)
        BankDirection.UNKNOWN -> formatVnd(amount)
    }
}

private fun whenText(tx: BankTransactionEntity): String {
    val at = BankRepository.occurredAt(tx)
    val day = java.time.Instant.ofEpochMilli(at).atZone(Zone).toLocalDate()
    val today = java.time.LocalDate.now(Zone)
    return HistoryGrouping.dayLabel(day, today) + " " + HistoryGrouping.timeLabel(at, Zone)
}

@Composable
private fun statusText(status: BankTxStatus): String = stringResource(
    when (status) {
        BankTxStatus.PENDING_REVIEW -> R.string.bank_pending_pill
        BankTxStatus.LINKED -> R.string.bank_status_linked
        BankTxStatus.TRANSFER -> R.string.bank_status_transfer
        BankTxStatus.IGNORED -> R.string.bank_status_ignored
    },
)

@Composable
private fun messageText(m: InboxMessage): String = when (m) {
    is InboxMessage.Imported -> stringResource(R.string.bank_msg_imported)
    InboxMessage.Duplicate -> stringResource(R.string.bank_msg_duplicate)
    is InboxMessage.Ignored -> stringResource(
        when (m.reason) {
            IgnoreReason.OTP -> R.string.bank_msg_ignored_otp
            IgnoreReason.PROMOTION -> R.string.bank_msg_ignored_promo
            IgnoreReason.FAILED -> R.string.bank_msg_ignored_failed
            IgnoreReason.SOURCE_OFF -> R.string.bank_msg_source_off
            else -> R.string.bank_msg_ignored_other
        },
    )
    InboxMessage.Saved -> stringResource(R.string.bank_msg_saved)
    InboxMessage.AlreadyHandled -> stringResource(R.string.bank_msg_already)
    InboxMessage.Failed -> stringResource(R.string.bank_msg_failed)
}
