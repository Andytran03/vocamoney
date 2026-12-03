package com.vocamoney.feature.voice

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vocamoney.R
import com.vocamoney.core.designsystem.DuoGlyph
import com.vocamoney.core.designsystem.DuoIcon
import com.vocamoney.core.designsystem.EmptyHalo
import com.vocamoney.core.designsystem.GlassCard
import com.vocamoney.core.designsystem.IconBadge
import com.vocamoney.core.designsystem.MicButton
import com.vocamoney.core.designsystem.NeonButton
import com.vocamoney.core.designsystem.PillTone
import com.vocamoney.core.designsystem.SectionLabel
import com.vocamoney.core.designsystem.Spacing
import com.vocamoney.core.designsystem.StatusPill
import com.vocamoney.core.designsystem.VocaColors
import com.vocamoney.core.designsystem.VocaType
import com.vocamoney.core.designsystem.categoryGlyph
import com.vocamoney.core.designsystem.categoryLabel
import com.vocamoney.core.designsystem.formatVnd
import com.vocamoney.domain.ledger.EditableItem
import com.vocamoney.domain.ledger.HistoryGrouping
import com.vocamoney.domain.model.CategorySeed
import com.vocamoney.domain.model.EntryType
import com.vocamoney.domain.model.PaymentMethod
import com.vocamoney.domain.parser.ClarificationReason
import com.vocamoney.domain.parser.DeferredIntent
import com.vocamoney.domain.parser.ParseContext
import com.vocamoney.domain.parser.RuleBasedIntentParser
import com.vocamoney.domain.saving.SavingClarification
import com.vocamoney.domain.saving.SavingNavigation
import java.time.Instant
import java.time.ZoneId

private val DisplayZone: ZoneId = ZoneId.of(ParseContext.DEFAULT_ZONE)

@Composable
fun VoiceRoute(
    viewModel: VoiceViewModel,
    onOpenHistory: () -> Unit,
    onOpenGrow: () -> Unit = {},
    onOpenGoal: (String) -> Unit = {},
    onBack: (() -> Unit)? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val bankContext by viewModel.bankContext.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // The microphone permission is asked only when the user taps the mic (VOI-01, BR-01).
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.onMicTap() else viewModel.onPermissionDenied()
    }
    val onMicTap = {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) viewModel.onMicTap() else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }
    val openAppSettings = {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
    VoiceScreen(
        state = state,
        micAvailable = viewModel.micAvailable,
        micSimulated = viewModel.micSimulated,
        onMicTap = onMicTap,
        onTypedSubmit = viewModel::onTypedSubmit,
        onItemChange = viewModel::onItemChange,
        onItemRemove = viewModel::onItemRemove,
        onAddItem = viewModel::onAddItem,
        onSave = viewModel::onSave,
        onCancel = viewModel::onCancel,
        onRecordAnother = viewModel::onRecordAnother,
        onOpenHistory = onOpenHistory,
        simulatorAvailable = viewModel.simulatorAvailable,
        onSimulateTap = viewModel::onSimulateTap,
        onOpenSettings = openAppSettings,
        onUndoSave = viewModel::onUndoSave,
        onSavingChange = viewModel::onSavingChange,
        onSavingConfirm = viewModel::onSavingConfirm,
        onOpenGrow = onOpenGrow,
        onOpenGoal = onOpenGoal,
        bankMode = viewModel.bankMode,
        bankContext = bankContext,
        onBack = onBack ?: {},
        onBankChoice = viewModel::onBankChoice,
        onSaveWithoutBank = viewModel::onSaveWithoutBank,
        onAcceptRemainder = viewModel::onAcceptRemainder,
        onUnlinkBank = viewModel::onUnlinkBank,
    )
}

/**
 * S05–S07: capture a sentence (real speech, typed, or simulated in debug builds), review the editable
 * draft, then save it. Nothing reaches the ledger before the user taps "Lưu".
 */
@Composable
fun VoiceScreen(
    state: VoiceUiState,
    micAvailable: Boolean,
    micSimulated: Boolean,
    onMicTap: () -> Unit,
    onTypedSubmit: (String) -> Unit,
    onItemChange: (Int, EditableItem) -> Unit,
    onItemRemove: (Int) -> Unit,
    onAddItem: () -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    onRecordAnother: () -> Unit,
    onOpenHistory: () -> Unit,
    simulatorAvailable: Boolean = false,
    onSimulateTap: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onUndoSave: () -> Unit = {},
    onSavingChange: (SavingProposal) -> Unit = {},
    onSavingConfirm: () -> Unit = {},
    onOpenGrow: () -> Unit = {},
    onOpenGoal: (String) -> Unit = {},
    bankMode: Boolean = false,
    bankContext: BankAttachment? = null,
    onBack: () -> Unit = {},
    onBankChoice: (String?) -> Unit = {},
    onSaveWithoutBank: () -> Unit = {},
    onAcceptRemainder: (Boolean) -> Unit = {},
    onUnlinkBank: () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = Spacing.gutter, vertical = Spacing.m),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        if (bankMode && state !is VoiceUiState.Saved) BankContextHeader(bankContext, onBack)
        when (state) {
            is VoiceUiState.Preview -> PreviewContent(state, onItemChange, onItemRemove, onAddItem, onSave, onCancel) {
                BankPreviewPanel(state, canUnlink = !bankMode, onAcceptRemainder = onAcceptRemainder, onUnlink = onUnlinkBank)
            }
            is VoiceUiState.BankChoose -> BankChooseContent(state, onBankChoice, onCancel)
            is VoiceUiState.BankNoMatch -> BankNoMatchContent(state, onSaveWithoutBank, onCancel)
            is VoiceUiState.Saved -> SavedContent(state, if (bankMode) onBack else onRecordAnother, onOpenHistory, onUndoSave)
            is VoiceUiState.SavingPreview -> SavingPreviewContent(state, onSavingChange, onSavingConfirm, onCancel)
            is VoiceUiState.SavingSaved -> SavingSavedContent(state, onRecordAnother, onOpenGoal)
            else -> CaptureContent(
                state, micAvailable, micSimulated, onMicTap, onTypedSubmit,
                simulatorAvailable, onSimulateTap, onCancel, onOpenSettings, onOpenGrow,
            )
        }
    }
}

@Composable
private fun CaptureContent(
    state: VoiceUiState,
    micAvailable: Boolean,
    micSimulated: Boolean,
    onMicTap: () -> Unit,
    onTypedSubmit: (String) -> Unit,
    simulatorAvailable: Boolean,
    onSimulateTap: () -> Unit,
    onCancel: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenGrow: () -> Unit,
) {
    var typed by rememberSaveable { mutableStateOf("") }
    // A sentence that needs an amount comes back into the field so the user only adds the number.
    LaunchedEffect(state) {
        if (state is VoiceUiState.Clarify) typed = state.transcript
    }
    val busy = state is VoiceUiState.Listening || state is VoiceUiState.Processing
    val submit = {
        if (typed.isNotBlank() && !busy) {
            onTypedSubmit(typed)
            typed = ""
        }
    }

    Text(
        text = stringResource(R.string.tab_voice),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.semantics { heading() },
    )
    MicButton(
        glyph = DuoGlyph.MIC,
        contentDescription = stringResource(
            if (micSimulated) R.string.voice_mic_simulated_description else R.string.voice_mic_description,
        ),
        enabled = micAvailable && !busy,
        onClick = onMicTap,
        modifier = Modifier.padding(top = Spacing.m),
    )
    if (micSimulated) {
        StatusPill(stringResource(R.string.voice_simulated_pill), PillTone.Pending)
    }
    if (state is VoiceUiState.Listening) {
        TextButton(onClick = onCancel) {
            Text(stringResource(R.string.voice_stop), style = MaterialTheme.typography.labelLarge, color = VocaColors.TextSecondary)
        }
    }
    Text(
        text = when (state) {
            is VoiceUiState.Listening -> stringResource(R.string.voice_listening)
            is VoiceUiState.Processing -> stringResource(R.string.voice_processing)
            else -> stringResource(R.string.voice_title)
        },
        style = MaterialTheme.typography.headlineSmall,
        textAlign = TextAlign.Center,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    Text(
        text = when {
            micSimulated -> stringResource(R.string.voice_simulated_hint)
            !micAvailable -> stringResource(R.string.voice_mic_unavailable)
            else -> stringResource(R.string.voice_tagline)
        },
        style = MaterialTheme.typography.bodyLarge,
        color = VocaColors.TextSecondary,
        textAlign = TextAlign.Center,
    )

    StateMessage(state, onOpenSettings, onOpenGrow)

    if (simulatorAvailable && !busy) {
        // Debug builds only: lets the flow run on an emulator without a Vietnamese recognizer.
        TextButton(onClick = onSimulateTap) {
            Text(stringResource(R.string.voice_simulate_button), style = MaterialTheme.typography.labelLarge, color = VocaColors.Pending)
        }
    }

    OutlinedTextField(
        value = typed,
        onValueChange = { typed = it.take(MAX_TYPED_CHARS) },
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.s),
        label = { Text(stringResource(R.string.voice_typed_label)) },
        singleLine = true,
        enabled = !busy,
        shape = RoundedCornerShape(20.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
        keyboardActions = KeyboardActions(onSend = { submit() }),
        trailingIcon = {
            IconButton(onClick = { submit() }, enabled = typed.isNotBlank() && !busy) {
                DuoIcon(DuoGlyph.SEND, contentDescription = stringResource(R.string.voice_typed_send), modifier = Modifier.size(22.dp))
            }
        },
    )

    SectionLabel(stringResource(R.string.voice_examples_title), Modifier.fillMaxWidth())
    GlassCard {
        Text(stringResource(R.string.voice_examples_hint), style = MaterialTheme.typography.bodyMedium, color = VocaColors.TextSecondary)
        listOf(R.string.voice_example_1, R.string.voice_example_2, R.string.voice_example_3).forEach { res ->
            val example = stringResource(res)
            Text(
                text = "“$example”",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = !busy, role = Role.Button) { typed = example }
                    .padding(vertical = Spacing.xs),
            )
        }
    }
}

/** The answer to the last sentence when it could not become a draft. */
@Composable
private fun StateMessage(state: VoiceUiState, onOpenSettings: () -> Unit, onOpenGrow: () -> Unit = {}) {
    val (transcript, message) = when (state) {
        is VoiceUiState.Clarify -> state.transcript to when (state.reason) {
            ClarificationReason.AMOUNT_MISSING ->
                if (state.description.isNotBlank()) {
                    stringResource(R.string.voice_clarify_missing, state.description)
                } else {
                    stringResource(R.string.voice_clarify_missing_generic)
                }
            ClarificationReason.AMOUNT_AMBIGUOUS -> stringResource(R.string.voice_clarify_ambiguous)
            ClarificationReason.AMOUNT_OUT_OF_RANGE -> stringResource(R.string.voice_clarify_range)
            ClarificationReason.TOO_MANY_ITEMS -> stringResource(R.string.voice_clarify_too_many)
        }
        is VoiceUiState.Deferred -> state.transcript to when (state.intent) {
            DeferredIntent.LINK_TRANSACTION -> stringResource(R.string.voice_deferred_link)
            DeferredIntent.EDIT_TRANSACTION -> stringResource(R.string.voice_deferred_edit)
        }
        is VoiceUiState.NotUnderstood -> state.transcript to stringResource(R.string.voice_not_understood)
        is VoiceUiState.AsrFailed -> null to when (state.code) {
            SpeechErrorCode.NO_SPEECH -> stringResource(R.string.voice_asr_no_speech)
            SpeechErrorCode.UNAVAILABLE -> stringResource(R.string.voice_asr_unavailable)
            SpeechErrorCode.BUSY -> stringResource(R.string.voice_asr_busy)
            else -> stringResource(R.string.voice_asr_failed)
        }
        VoiceUiState.PermissionDenied -> null to stringResource(R.string.voice_permission_denied)
        is VoiceUiState.Undone -> null to stringResource(R.string.voice_undone, state.count)
        is VoiceUiState.SavingClarify -> state.transcript to stringResource(savingClarifyText(state.reason))
        is VoiceUiState.SavingOpen -> state.transcript to stringResource(
            when (state.target) {
                SavingNavigation.QUERY_SAVING, SavingNavigation.QUERY_GOAL_FORECAST -> R.string.voice_saving_query
                else -> R.string.voice_saving_challenge
            },
        )
        else -> return
    }
    GlassCard(modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
        if (transcript != null) {
            Text(stringResource(R.string.voice_heard, transcript), style = MaterialTheme.typography.titleMedium)
        }
        Text(message, style = MaterialTheme.typography.bodyLarge, color = VocaColors.Pending)
        if (state is VoiceUiState.SavingOpen || state is VoiceUiState.SavingClarify) {
            TextButton(onClick = onOpenGrow) {
                Text(stringResource(R.string.dashboard_grow_open), style = MaterialTheme.typography.labelLarge, color = VocaColors.BrandGreen)
            }
        }
        if (state is VoiceUiState.PermissionDenied) {
            TextButton(onClick = onOpenSettings) {
                Text(stringResource(R.string.voice_open_settings), style = MaterialTheme.typography.labelLarge, color = VocaColors.BrandGreen)
            }
        }
    }
}

@Composable
private fun PreviewContent(
    state: VoiceUiState.Preview,
    onItemChange: (Int, EditableItem) -> Unit,
    onItemRemove: (Int) -> Unit,
    onAddItem: () -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    bankPanel: @Composable () -> Unit = {},
) {
    Text(
        text = stringResource(R.string.preview_title),
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.semantics { heading() },
    )
    StatusPill(stringResource(R.string.preview_draft_pill), PillTone.Pending)
    Text(
        stringResource(R.string.voice_heard, state.origin.transcript),
        style = MaterialTheme.typography.bodyLarge,
        color = VocaColors.TextSecondary,
        textAlign = TextAlign.Center,
    )
    val now = System.currentTimeMillis()
    val day = HistoryGrouping.dayLabel(
        Instant.ofEpochMilli(state.origin.occurredAtUtc).atZone(DisplayZone).toLocalDate(),
        Instant.ofEpochMilli(now).atZone(DisplayZone).toLocalDate(),
    )
    Text(
        stringResource(R.string.preview_when, day, HistoryGrouping.timeLabel(state.origin.occurredAtUtc, DisplayZone)),
        style = MaterialTheme.typography.bodyMedium,
        color = VocaColors.TextMuted,
    )

    state.items.forEachIndexed { index, item ->
        ItemEditor(
            index = index,
            item = item,
            removable = state.items.size > 1,
            enabled = !state.saving,
            onChange = { onItemChange(index, it) },
            onRemove = { onItemRemove(index) },
        )
    }

    if (state.items.size < RuleBasedIntentParser.MAX_ITEMS) {
        TextButton(onClick = onAddItem, enabled = !state.saving) {
            DuoIcon(DuoGlyph.PLUS, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(Spacing.s))
            Text(stringResource(R.string.preview_add_item), style = MaterialTheme.typography.labelLarge, color = VocaColors.BrandGreen)
        }
    }

    bankPanel()

    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.preview_total), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            val total = state.total
            Text(
                text = if (total != null) formatVnd(total) else stringResource(R.string.preview_total_invalid),
                style = if (total != null) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.bodyMedium,
                color = if (total != null) VocaColors.BrandGreen else VocaColors.Danger,
            )
        }
    }

    if (state.saveFailed) {
        Text(
            stringResource(R.string.preview_save_failed),
            style = MaterialTheme.typography.bodyLarge,
            color = VocaColors.Danger,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
        )
    }
    NeonButton(
        text = when {
            state.saving -> stringResource(R.string.preview_saving)
            state.items.size > 1 -> stringResource(R.string.preview_save_many, state.items.size)
            else -> stringResource(R.string.preview_save)
        },
        onClick = onSave,
        enabled = state.canSave,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.s),
    )
    TextButton(onClick = onCancel, enabled = !state.saving) {
        Text(stringResource(R.string.preview_cancel), style = MaterialTheme.typography.labelLarge, color = VocaColors.TextSecondary)
    }
}

/** One editable entry: description, amount, category and payment. Reused by the entry detail screen (L4). */
@Composable
internal fun ItemEditor(
    index: Int,
    item: EditableItem,
    removable: Boolean,
    enabled: Boolean,
    onChange: (EditableItem) -> Unit,
    onRemove: () -> Unit,
    title: String? = null,
) {
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(categoryGlyph(item.categoryId))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title ?: stringResource(R.string.preview_item_title, index + 1), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(if (item.type == EntryType.INCOME) R.string.preview_type_income else R.string.preview_type_expense),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (item.type == EntryType.INCOME) VocaColors.BrandGreen else VocaColors.TextSecondary,
                )
            }
            if (removable) {
                IconButton(onClick = onRemove, enabled = enabled) {
                    DuoIcon(
                        DuoGlyph.TRASH,
                        contentDescription = stringResource(R.string.preview_remove_item),
                        color = VocaColors.Danger,
                        accent = VocaColors.Danger,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
        OutlinedTextField(
            value = item.description,
            onValueChange = { onChange(item.copy(description = it)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.preview_description)) },
            singleLine = true,
            enabled = enabled,
            isError = item.descriptionError,
            supportingText = if (item.descriptionError) {
                { Text(stringResource(R.string.preview_description_error)) }
            } else {
                null
            },
            shape = RoundedCornerShape(16.dp),
        )
        val amount = item.amount
        OutlinedTextField(
            value = item.amountText,
            onValueChange = { onChange(item.copy(amountText = it.take(MAX_AMOUNT_CHARS))) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.preview_amount)) },
            singleLine = true,
            enabled = enabled,
            isError = amount == null,
            textStyle = MaterialTheme.typography.titleLarge,
            supportingText = {
                Text(if (amount != null) amount.format() else stringResource(R.string.preview_amount_error))
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            shape = RoundedCornerShape(16.dp),
        )

        Text(stringResource(R.string.preview_category), style = MaterialTheme.typography.labelMedium, color = VocaColors.TextMuted)
        if (item.categoryId == CategorySeed.UNCATEGORIZED) {
            StatusPill(stringResource(R.string.preview_category_review), PillTone.Pending)
        }
        ChipRow {
            EditableItem.categoryOptions(item.type).forEach { id ->
                FilterChip(
                    selected = id == item.categoryId,
                    onClick = { onChange(item.copy(categoryId = id)) },
                    enabled = enabled,
                    label = { Text(categoryLabel(id)) },
                    leadingIcon = {
                        DuoIcon(categoryGlyph(id), contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                )
            }
        }

        Text(stringResource(R.string.preview_payment), style = MaterialTheme.typography.labelMedium, color = VocaColors.TextMuted)
        ChipRow {
            PaymentMethod.entries.forEach { method ->
                FilterChip(
                    selected = method == item.paymentMethod,
                    onClick = { onChange(item.copy(paymentMethod = method)) },
                    enabled = enabled,
                    label = { Text(stringResource(paymentLabel(method))) },
                )
            }
        }
    }
}

@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        content()
    }
}

private fun paymentLabel(method: PaymentMethod): Int = when (method) {
    PaymentMethod.CASH -> R.string.payment_cash
    PaymentMethod.BANK -> R.string.payment_bank
    PaymentMethod.OTHER -> R.string.payment_other
    PaymentMethod.UNKNOWN -> R.string.payment_unknown
}

@Composable
private fun SavedContent(state: VoiceUiState.Saved, onRecordAnother: () -> Unit, onOpenHistory: () -> Unit, onUndoSave: () -> Unit) {
    Spacer(Modifier.size(Spacing.xl))
    EmptyHalo(DuoGlyph.CHECK)
    Text(
        stringResource(R.string.saved_title),
        style = MaterialTheme.typography.headlineSmall,
        modifier = Modifier.semantics {
            heading()
            liveRegion = LiveRegionMode.Polite
        },
    )
    Text(
        text = (if (state.type == EntryType.INCOME) "+" else "−") + formatVnd(state.totalDong),
        style = VocaType.AmountXl,
        color = if (state.type == EntryType.INCOME) VocaColors.BrandGreen else VocaColors.TextPrimary,
    )
    Text(
        text = if (state.alreadySaved) stringResource(R.string.saved_already) else stringResource(R.string.saved_detail, state.count),
        style = MaterialTheme.typography.bodyLarge,
        color = VocaColors.TextSecondary,
        textAlign = TextAlign.Center,
    )
    NeonButton(
        text = stringResource(R.string.saved_again),
        onClick = onRecordAnother,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.m),
    )
    TextButton(onClick = onOpenHistory) {
        Text(stringResource(R.string.saved_open_history), style = MaterialTheme.typography.labelLarge, color = VocaColors.BrandGreen)
    }
    if (!state.alreadySaved) {
        TextButton(onClick = onUndoSave) {
            DuoIcon(DuoGlyph.UNDO, contentDescription = null, color = VocaColors.TextSecondary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(Spacing.s))
            Text(stringResource(R.string.saved_undo), style = MaterialTheme.typography.labelLarge, color = VocaColors.TextSecondary)
        }
    }
}

private const val MAX_TYPED_CHARS = 200
private const val MAX_AMOUNT_CHARS = 20
