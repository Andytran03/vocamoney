package com.vocamoney.feature.voice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vocamoney.VocaMoneyApp
import com.vocamoney.data.ledger.ConfirmedItem
import com.vocamoney.data.ledger.LedgerRepository
import com.vocamoney.data.ledger.SaveOutcome
import com.vocamoney.data.ledger.SaveRequest
import com.vocamoney.domain.ledger.DraftTotals
import com.vocamoney.domain.ledger.EditableItem
import com.vocamoney.domain.model.EntrySource
import com.vocamoney.domain.model.EntryType
import com.vocamoney.domain.parser.ClarificationReason
import com.vocamoney.domain.parser.DeferredIntent
import com.vocamoney.domain.parser.IntentParser
import com.vocamoney.domain.parser.ParseContext
import com.vocamoney.domain.parser.ParseResult
import com.vocamoney.domain.parser.RuleBasedIntentParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/** Where the draft came from, kept until it is saved (source traceability, LED-06). */
data class DraftOrigin(
    val idempotencyKey: String,
    val transcript: String,
    val recognizerProvider: String,
    val source: EntrySource,
    val occurredAtUtc: Long,
)

/** Voice screen states (PRD §5). Each error state offers a way back. */
sealed interface VoiceUiState {
    data object Idle : VoiceUiState

    data class Listening(val simulated: Boolean) : VoiceUiState

    data class Processing(val transcript: String) : VoiceUiState

    data class Preview(
        val origin: DraftOrigin,
        val items: List<EditableItem>,
        val saving: Boolean = false,
        val saveFailed: Boolean = false,
    ) : VoiceUiState {
        val total: Long? get() = DraftTotals.total(items)
        val canSave: Boolean get() = !saving && DraftTotals.canSave(items)
    }

    /** VALIDATION_NEEDED: the sentence is missing an amount or the amount is unclear (VOI-06). */
    data class Clarify(val transcript: String, val reason: ClarificationReason, val description: String) : VoiceUiState

    /** Understood, but handled in a later slice; nothing is written. */
    data class Deferred(val transcript: String, val intent: DeferredIntent) : VoiceUiState

    data class NotUnderstood(val transcript: String) : VoiceUiState

    data class AsrFailed(val code: String) : VoiceUiState

    /** PERMISSION_DENIED: the typed sentence still works (VOI-07). */
    data object PermissionDenied : VoiceUiState

    data class Saved(
        val count: Int,
        val totalDong: Long,
        val type: EntryType,
        val alreadySaved: Boolean,
        val entryIds: List<String> = emptyList(),
    ) : VoiceUiState

    /** The last save was undone; the entries are soft-deleted with an audit event (UF-01 Undo). */
    data class Undone(val count: Int) : VoiceUiState
}

class VoiceViewModel(
    private val parser: IntentParser,
    private val repository: LedgerRepository,
    private val speechInput: SpeechInput?,
    private val simulator: SpeechInput? = null,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newKey: () -> String = { UUID.randomUUID().toString() },
) : ViewModel() {

    private val _state = MutableStateFlow<VoiceUiState>(VoiceUiState.Idle)
    val state: StateFlow<VoiceUiState> = _state.asStateFlow()

    val micAvailable: Boolean get() = speechInput != null
    val micSimulated: Boolean get() = speechInput?.isSimulated == true

    private var work: Job? = null

    /** Debug builds only: a button that speaks a sample sentence. */
    val simulatorAvailable: Boolean get() = simulator != null

    /** Call only once the microphone permission is granted; the screen asks for it just in time. */
    fun onMicTap() {
        listenWith(speechInput ?: return)
    }

    fun onSimulateTap() {
        listenWith(simulator ?: return)
    }

    /** The user said no to the microphone. Nothing is retried automatically (BR-01). */
    fun onPermissionDenied() {
        work?.cancel()
        _state.value = VoiceUiState.PermissionDenied
    }

    private fun listenWith(input: SpeechInput) {
        if (_state.value !is VoiceUiState.Idle && !isRestartable(_state.value)) return
        _state.value = VoiceUiState.Listening(simulated = input.isSimulated)
        work = viewModelScope.launch {
            when (val heard = input.listen()) {
                is SpeechResult.Transcript -> parse(heard.text, input.providerName, EntrySource.VOICE)
                is SpeechResult.Failed -> _state.value =
                    if (heard.code == SpeechErrorCode.PERMISSION) VoiceUiState.PermissionDenied else VoiceUiState.AsrFailed(heard.code)
            }
        }
    }

    /** Typed fallback, works without a microphone (VOI-07). */
    fun onTypedSubmit(text: String) {
        if (text.isBlank()) return
        if (_state.value is VoiceUiState.Listening || _state.value is VoiceUiState.Processing) return
        work = viewModelScope.launch { parse(text.trim(), TYPED_PROVIDER, EntrySource.MANUAL) }
    }

    private suspend fun parse(transcript: String, provider: String, source: EntrySource) {
        _state.value = VoiceUiState.Processing(transcript)
        val result = try {
            parser.parse(transcript, ParseContext(nowUtcMillis = clock()))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // PARSER_ERROR: show the sentence again rather than guess.
            ParseResult.Unknown
        }
        _state.value = when (result) {
            is ParseResult.Draft -> VoiceUiState.Preview(
                origin = DraftOrigin(newKey(), transcript, provider, source, result.occurredAtUtc),
                items = result.items.map(EditableItem::from) + result.itemsMissingAmount.map { description ->
                    EditableItem.blank(result.items.first().type, description)
                },
            )
            is ParseResult.NeedClarification -> VoiceUiState.Clarify(transcript, result.reason, result.description)
            is ParseResult.Deferred -> VoiceUiState.Deferred(transcript, result.intent)
            ParseResult.Unknown -> VoiceUiState.NotUnderstood(transcript)
        }
    }

    fun onItemChange(index: Int, item: EditableItem) = updatePreview { preview ->
        if (index !in preview.items.indices) preview
        else preview.copy(items = preview.items.toMutableList().also { it[index] = item }, saveFailed = false)
    }

    /** Adds an empty row, e.g. for something the sentence forgot (VOI-05). */
    fun onAddItem() = updatePreview { preview ->
        if (preview.items.size >= RuleBasedIntentParser.MAX_ITEMS) preview
        else preview.copy(items = preview.items + EditableItem.blank(preview.items.first().type, ""))
    }

    fun onItemRemove(index: Int) = updatePreview { preview ->
        if (preview.items.size <= 1 || index !in preview.items.indices) preview
        else preview.copy(items = preview.items.filterIndexed { i, _ -> i != index })
    }

    /** Saves every row in one transaction. A second tap while saving does nothing (LED-02). */
    fun onSave() {
        val preview = _state.value as? VoiceUiState.Preview ?: return
        if (!preview.canSave) return
        _state.value = preview.copy(saving = true, saveFailed = false)
        work = viewModelScope.launch {
            val origin = preview.origin
            val items = preview.items.map {
                ConfirmedItem(it.description.trim(), it.amount!!, it.categoryId, it.type, it.paymentMethod)
            }
            try {
                val outcome = repository.save(
                    SaveRequest(origin.idempotencyKey, origin.transcript, origin.recognizerProvider, origin.source, origin.occurredAtUtc, items),
                )
                _state.value = VoiceUiState.Saved(
                    count = items.size,
                    totalDong = items.sumOf { it.amount.dong },
                    type = items.first().type,
                    alreadySaved = outcome is SaveOutcome.AlreadySaved,
                    entryIds = outcome.entryIds,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // SAVE_FAILED: keep the edited draft so the user can retry with the same key.
                _state.value = preview.copy(saving = false, saveFailed = true)
            }
        }
    }

    /** Cancel never writes to the ledger (VOI-08). */
    fun onCancel() {
        val current = _state.value
        if (current is VoiceUiState.Preview && current.saving) return
        work?.cancel()
        _state.value = VoiceUiState.Idle
    }

    fun onUndoSave() {
        val saved = _state.value as? VoiceUiState.Saved ?: return
        if (saved.alreadySaved || saved.entryIds.isEmpty()) return
        work = viewModelScope.launch {
            val removed = try {
                repository.delete(saved.entryIds)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            if (removed.isNotEmpty()) {
                // The history banner would offer a second undo for the same thing; this screen already says it.
                repository.dismissLastDeletion()
                _state.value = VoiceUiState.Undone(removed.size)
            }
        }
    }

    /** "Ghi thêm" goes straight back to ready (VOI-09). */
    fun onRecordAnother() {
        _state.value = VoiceUiState.Idle
    }

    private fun isRestartable(state: VoiceUiState) = state is VoiceUiState.Clarify || state is VoiceUiState.Deferred ||
        state is VoiceUiState.NotUnderstood || state is VoiceUiState.AsrFailed || state is VoiceUiState.Saved ||
        state is VoiceUiState.PermissionDenied || state is VoiceUiState.Undone

    private fun updatePreview(transform: (VoiceUiState.Preview) -> VoiceUiState.Preview) {
        _state.update { current -> if (current is VoiceUiState.Preview && !current.saving) transform(current) else current }
    }

    companion object {
        const val TYPED_PROVIDER = "typed"

        fun factory(app: VocaMoneyApp): ViewModelProvider.Factory = viewModelFactory {
            initializer { VoiceViewModel(app.parser, app.ledgerRepository, app.speechInput, app.speechSimulator) }
        }
    }
}
