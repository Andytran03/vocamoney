package com.vocamoney.feature.voice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vocamoney.VocaMoneyApp
import com.vocamoney.data.bank.BankRepository
import com.vocamoney.data.ledger.BankLink
import com.vocamoney.data.ledger.BankRefusal
import com.vocamoney.data.ledger.ConfirmedItem
import com.vocamoney.data.ledger.LedgerRepository
import com.vocamoney.data.ledger.SaveOutcome
import com.vocamoney.data.ledger.SaveRequest
import com.vocamoney.domain.bank.AllocationCheck
import com.vocamoney.domain.bank.BankAllocation
import com.vocamoney.domain.bank.BankCandidate
import com.vocamoney.domain.bank.BankDirection
import com.vocamoney.domain.bank.BankMatcher
import com.vocamoney.domain.bank.BankTxStatus
import com.vocamoney.domain.bank.BankVoice
import com.vocamoney.domain.bank.MatchResult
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
import com.vocamoney.data.saving.MoveOutcome
import com.vocamoney.data.saving.MoveRequest
import com.vocamoney.data.saving.SavingRepository
import com.vocamoney.domain.saving.GoalDraft
import com.vocamoney.domain.saving.GoalLifecycle
import com.vocamoney.domain.saving.GoalRef
import com.vocamoney.domain.saving.GoalRules
import com.vocamoney.domain.saving.SavingClarification
import com.vocamoney.domain.saving.SavingEntryKind
import com.vocamoney.domain.saving.SavingIntent
import com.vocamoney.domain.saving.SavingIntentParser
import com.vocamoney.domain.saving.SavingNavigation
import com.vocamoney.domain.saving.SavingRejection
import kotlinx.coroutines.flow.first
import java.time.LocalDate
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

/**
 * The bank transaction a draft is tied to (L8). The amount is the bank's and is never edited;
 * [spokenDong] is what the user said when it differs, shown as a conflict (BNK-07).
 */
data class BankAttachment(
    val transactionId: String,
    val amountDong: Long,
    val direction: BankDirection,
    val counterparty: String?,
    val atUtc: Long,
    val spokenDong: Long? = null,
)

/** A saving sentence turned into an editable proposal (slice S2). Only IDs from [goals] can be chosen. */
sealed interface SavingProposal {
    data class NewGoal(val name: String, val targetText: String, val deadline: LocalDate?) : SavingProposal

    /** [goalId] stays null until one goal is resolved or picked from the list (several matches, S08). */
    data class Move(val kind: SavingEntryKind, val amountText: String, val goalId: String?, val goalWords: String) : SavingProposal
}

sealed interface SavingFailure {
    data class Rejected(val reason: SavingRejection) : SavingFailure
    data object Conflict : SavingFailure
    data object Failed : SavingFailure
}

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
        /** L8: the bank transaction these rows will be linked to. */
        val bank: BankAttachment? = null,
        /** The user accepted that part of the bank amount stays unallocated (BR-05). */
        val acceptRemainder: Boolean = false,
        val bankRefused: BankRefusal? = null,
    ) : VoiceUiState {
        val total: Long? get() = DraftTotals.total(items)
        val allocation: AllocationCheck?
            get() = bank?.let { b -> total?.let { BankAllocation.check(b.amountDong, items.map { it.amount!!.dong }) } }
        val canSave: Boolean
            get() = !saving && DraftTotals.canSave(items) && when (allocation) {
                null, AllocationCheck.Balanced -> true
                is AllocationCheck.Unallocated -> acceptRemainder
                else -> false
            }
    }

    /** L8: several pending bank payments fit the sentence; the user picks one or none (BR-07). */
    data class BankChoose(val preview: Preview, val candidates: List<BankCandidate>) : VoiceUiState

    /** L8: "vừa chuyển khoản" but no pending payment of that amount; nothing is linked. */
    data class BankNoMatch(val preview: Preview) : VoiceUiState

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

    /** S2: a goal to create, or money to put in or take out, waiting for "Xác nhận". */
    data class SavingPreview(
        val origin: DraftOrigin,
        val proposal: SavingProposal,
        /** Open goals the user can pick; matching ones first. */
        val goals: List<GoalRef>,
        val today: LocalDate,
        val saving: Boolean = false,
        val failure: SavingFailure? = null,
    ) : VoiceUiState {
        val amountDong: Long?
            get() = when (proposal) {
                is SavingProposal.NewGoal -> GoalRules.parseTarget(proposal.targetText)?.dong
                is SavingProposal.Move -> GoalRules.parseAmount(proposal.amountText)?.dong
            }
        val canSave: Boolean
            get() = !saving && when (proposal) {
                is SavingProposal.NewGoal -> GoalRules.validate(GoalDraft(proposal.name, proposal.targetText, proposal.deadline), today) != null
                is SavingProposal.Move -> proposal.goalId != null && amountDong != null
            }
    }

    /** The saving sentence needs something more; nothing is written (spec v2.1 §5). */
    data class SavingClarify(val transcript: String, val reason: SavingClarification) : VoiceUiState

    /** A question or a challenge request: it opens Tích lũy rather than answering by voice. */
    data class SavingOpen(val transcript: String, val target: SavingNavigation) : VoiceUiState

    data class SavingSaved(
        val goalId: String,
        val goalName: String,
        val kind: SavingEntryKind?,
        val amountDong: Long,
        val alreadySaved: Boolean = false,
    ) : VoiceUiState
}

class VoiceViewModel(
    private val parser: IntentParser,
    private val repository: LedgerRepository,
    private val speechInput: SpeechInput?,
    private val simulator: SpeechInput? = null,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newKey: () -> String = { UUID.randomUUID().toString() },
    private val saving: SavingRepository? = null,
    private val bank: BankRepository? = null,
    /** Opened from the bank inbox: every sentence describes this transaction (UF-03). */
    private val bankTxId: String? = null,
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

    /** True when this screen was opened from the bank inbox for one transaction. */
    val bankMode: Boolean get() = bankTxId != null

    /** Shown above the mic when this screen was opened for one bank transaction. */
    val bankContext: StateFlow<BankAttachment?> = MutableStateFlow<BankAttachment?>(null).also { flow ->
        if (bank != null && bankTxId != null) {
            viewModelScope.launch { flow.value = runCatching { attachmentFor(bankTxId) }.getOrNull() }
        }
    }

    private suspend fun attachmentFor(id: String): BankAttachment? {
        val tx = bank?.get(id) ?: return null
        if (tx.status != BankTxStatus.PENDING_REVIEW) return null
        val amount = tx.amountVnd ?: return null
        return BankAttachment(tx.id, amount, tx.direction, tx.counterparty, BankRepository.occurredAt(tx))
    }

    private suspend fun parse(transcript: String, provider: String, source: EntrySource) {
        _state.value = VoiceUiState.Processing(transcript)
        if (bankTxId != null) {
            parseForBank(transcript, provider, source)
            return
        }
        if (parseSaving(transcript, provider, source)) return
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
            is ParseResult.Deferred ->
                if (result.intent == DeferredIntent.LINK_TRANSACTION && bank != null) linkSpoken(transcript, provider, source)
                else VoiceUiState.Deferred(transcript, result.intent)
            ParseResult.Unknown -> VoiceUiState.NotUnderstood(transcript)
        }
    }

    private suspend fun safeParse(text: String): ParseResult = try {
        parser.parse(text, ParseContext(nowUtcMillis = clock()))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        ParseResult.Unknown
    }

    /**
     * UF-03: the screen was opened for one transaction. The amount comes from the bank; a
     * sentence without an amount ("Tiền ăn trưa") is fine (BR-02).
     */
    private suspend fun parseForBank(transcript: String, provider: String, source: EntrySource) {
        val attachment = attachmentFor(bankTxId!!)
        if (attachment == null) {
            _state.value = VoiceUiState.NotUnderstood(transcript)
            return
        }
        val result = safeParse(BankVoice.stripLinkWords(transcript))
        val spoken = (result as? ParseResult.Draft)?.items?.map(EditableItem::from).orEmpty()
        val rows = BankVoice.rows(transcript, spoken, attachment.amountDong, attachment.direction)
        _state.value = VoiceUiState.Preview(
            origin = DraftOrigin(newKey(), transcript, provider, source, attachment.atUtc),
            items = rows,
            bank = attachment.copy(spokenDong = BankVoice.conflict(spoken, attachment.amountDong)),
        )
    }

    /** "85 nghìn vừa chuyển khoản là ăn trưa": find the payment, never invent one (BNK-06). */
    private suspend fun linkSpoken(transcript: String, provider: String, source: EntrySource): VoiceUiState {
        val draft = safeParse(BankVoice.stripLinkWords(transcript)) as? ParseResult.Draft
            ?: return VoiceUiState.Deferred(transcript, DeferredIntent.LINK_TRANSACTION)
        val items = draft.items.map(EditableItem::from)
        val plain = VoiceUiState.Preview(DraftOrigin(newKey(), transcript, provider, source, draft.occurredAtUtc), items)
        val candidates = try {
            bank?.candidates().orEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
        return when (val match = BankMatcher.match(DraftTotals.total(items), clock(), candidates)) {
            MatchResult.None -> VoiceUiState.BankNoMatch(plain)
            is MatchResult.One -> attach(plain, match.candidate) ?: VoiceUiState.BankNoMatch(plain)
            is MatchResult.Choose -> VoiceUiState.BankChoose(plain, match.candidates)
        }
    }

    private suspend fun attach(preview: VoiceUiState.Preview, candidate: BankCandidate): VoiceUiState.Preview? {
        val attachment = attachmentFor(candidate.id) ?: return null
        val spoken = preview.items
        val rows = BankVoice.rows(preview.origin.transcript, spoken, attachment.amountDong, attachment.direction)
        return preview.copy(
            origin = preview.origin.copy(occurredAtUtc = attachment.atUtc),
            items = rows,
            bank = attachment.copy(spokenDong = BankVoice.conflict(spoken, attachment.amountDong)),
        )
    }

    /** The user picked one of several payments, or null for "none of these". */
    fun onBankChoice(transactionId: String?) {
        val choose = _state.value as? VoiceUiState.BankChoose ?: return
        val candidate = choose.candidates.firstOrNull { it.id == transactionId }
        if (candidate == null) {
            _state.value = choose.preview
            return
        }
        work = viewModelScope.launch { _state.value = attach(choose.preview, candidate) ?: choose.preview }
    }

    /** "Lưu như khoản thường" after no payment matched. */
    fun onSaveWithoutBank() {
        val noMatch = _state.value as? VoiceUiState.BankNoMatch ?: return
        _state.value = noMatch.preview
    }

    fun onAcceptRemainder(accept: Boolean) = updatePreview { it.copy(acceptRemainder = accept) }

    /** Drops the suggested link; the rows stay as a normal entry. Not offered from the inbox. */
    fun onUnlinkBank() = updatePreview { p ->
        if (bankTxId != null) p else p.copy(bank = null, acceptRemainder = false, bankRefused = null)
    }

    /**
     * Saving sentences go first; anything that is not about saving returns false and the
     * expense parser reads it exactly as before (U01–U17 unchanged).
     */
    private suspend fun parseSaving(transcript: String, provider: String, source: EntrySource): Boolean {
        val repo = saving ?: return false
        val (intent, open) = try {
            val open = repo.observeGoals().first().map { GoalRef(it.goal.id, it.goal.name, it.goal.lifecycle) }
                .filter { it.lifecycle != GoalLifecycle.ARCHIVED }
            SavingIntentParser.parse(transcript, open, repo.today()) to open
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null to emptyList()
        }
        intent ?: return false
        val origin = DraftOrigin(newKey(), transcript, provider, source, clock())
        _state.value = when (intent) {
            is SavingIntent.CreateGoal -> VoiceUiState.SavingPreview(
                origin, SavingProposal.NewGoal(intent.name, intent.target.dong.toString(), intent.deadline), open, repo.today(),
            )
            is SavingIntent.Move -> VoiceUiState.SavingPreview(
                origin,
                SavingProposal.Move(intent.kind, intent.amount.dong.toString(), intent.matches.singleOrNull()?.id, intent.goalWords),
                // Matching goals first, so a pick list (several "Du lịch") is at hand.
                intent.matches + open.filter { o -> intent.matches.none { it.id == o.id } },
                repo.today(),
            )
            is SavingIntent.Clarify -> VoiceUiState.SavingClarify(transcript, intent.reason)
            is SavingIntent.Navigate -> VoiceUiState.SavingOpen(transcript, intent.target)
        }
        return true
    }

    fun onSavingChange(proposal: SavingProposal) = _state.update { current ->
        if (current is VoiceUiState.SavingPreview && !current.saving) current.copy(proposal = proposal, failure = null) else current
    }

    /** Explicit confirm; the draft's key makes a second tap or a retry write once. */
    fun onSavingConfirm() {
        val preview = _state.value as? VoiceUiState.SavingPreview ?: return
        val repo = saving ?: return
        if (!preview.canSave) return
        _state.value = preview.copy(saving = true, failure = null)
        work = viewModelScope.launch {
            val next: VoiceUiState = try {
                when (val p = preview.proposal) {
                    is SavingProposal.NewGoal -> {
                        val valid = GoalRules.validate(GoalDraft(p.name, p.targetText, p.deadline), preview.today)!!
                        VoiceUiState.SavingSaved(repo.createGoal(valid), valid.name, null, valid.target.dong)
                    }
                    is SavingProposal.Move -> {
                        val goalId = p.goalId!!
                        val amount = preview.amountDong!!
                        val request = MoveRequest(preview.origin.idempotencyKey, goalId, p.kind, amount, repo.today(), null, EntrySource.VOICE)
                        val outcome = if (p.kind == SavingEntryKind.ALLOCATE) repo.allocate(request) else repo.release(request)
                        val name = preview.goals.firstOrNull { it.id == goalId }?.name.orEmpty()
                        when (outcome) {
                            is MoveOutcome.Done -> VoiceUiState.SavingSaved(goalId, name, p.kind, amount)
                            is MoveOutcome.AlreadyDone -> VoiceUiState.SavingSaved(goalId, name, p.kind, amount, alreadySaved = true)
                            MoveOutcome.Conflict -> preview.copy(failure = SavingFailure.Conflict)
                            is MoveOutcome.Rejected -> preview.copy(failure = SavingFailure.Rejected(outcome.reason))
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                preview.copy(failure = SavingFailure.Failed)
            }
            _state.value = next
        }
    }

    fun onItemChange(index: Int, item: EditableItem) = updatePreview { preview ->
        if (index !in preview.items.indices) preview
        else preview.copy(items = preview.items.toMutableList().also { it[index] = item }, saveFailed = false, bankRefused = null)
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
                val link = preview.bank?.let { BankLink(it.transactionId, allowUnallocated = preview.acceptRemainder) }
                val outcome = repository.save(
                    SaveRequest(origin.idempotencyKey, origin.transcript, origin.recognizerProvider, origin.source, origin.occurredAtUtc, items, link),
                )
                if (outcome is SaveOutcome.BankRefused) {
                    _state.value = preview.copy(saving = false, bankRefused = outcome.reason)
                    return@launch
                }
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
        if (current is VoiceUiState.SavingPreview && current.saving) return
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
        state is VoiceUiState.PermissionDenied || state is VoiceUiState.Undone ||
        state is VoiceUiState.SavingClarify || state is VoiceUiState.SavingOpen || state is VoiceUiState.SavingSaved ||
        state is VoiceUiState.BankChoose || state is VoiceUiState.BankNoMatch

    private fun updatePreview(transform: (VoiceUiState.Preview) -> VoiceUiState.Preview) {
        _state.update { current -> if (current is VoiceUiState.Preview && !current.saving) transform(current) else current }
    }

    companion object {
        const val TYPED_PROVIDER = "typed"

        fun factory(app: VocaMoneyApp): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                VoiceViewModel(app.parser, app.ledgerRepository, app.speechInput, app.speechSimulator, saving = app.savingRepository, bank = app.bankRepository)
            }
        }

        /** Opened from the bank inbox for one transaction (L8). */
        fun bankFactory(app: VocaMoneyApp, transactionId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                VoiceViewModel(
                    app.parser, app.ledgerRepository, app.speechInput, app.speechSimulator,
                    bank = app.bankRepository, bankTxId = transactionId,
                )
            }
        }
    }
}
