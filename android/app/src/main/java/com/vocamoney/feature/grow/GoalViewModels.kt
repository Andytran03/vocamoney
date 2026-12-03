package com.vocamoney.feature.grow

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vocamoney.VocaMoneyApp
import com.vocamoney.data.saving.MoveOutcome
import com.vocamoney.data.saving.MoveRequest
import com.vocamoney.data.saving.SavingRepository
import com.vocamoney.domain.saving.GoalDraft
import com.vocamoney.domain.saving.GoalError
import com.vocamoney.domain.saving.GoalLifecycle
import com.vocamoney.domain.saving.GoalProgress
import com.vocamoney.domain.saving.GoalRules
import com.vocamoney.domain.saving.SavingEntryKind
import com.vocamoney.domain.saving.SavingEntryLine
import com.vocamoney.domain.saving.SavingGoal
import com.vocamoney.domain.saving.SavingPlan
import com.vocamoney.domain.saving.SavingPlanner
import com.vocamoney.domain.saving.SavingRejection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID

// ---------------------------------------------------------------------------------------------
// Create / edit goal (SAV-01, SAV-02)

data class GoalEditState(
    val loading: Boolean = true,
    val today: LocalDate,
    val draft: GoalDraft = GoalDraft(name = "", targetText = "", deadline = null),
    /** The goal being edited; null when creating. */
    val original: SavingGoal? = null,
    val originalNet: Long = 0,
    val others: List<SavingGoal> = emptyList(),
    val saving: Boolean = false,
    val failed: Boolean = false,
    val savedId: String? = null,
    /** Errors show only after the user has typed or tried to save, not on an empty form. */
    val showErrors: Boolean = false,
) {
    val isEdit: Boolean get() = original != null
    val errors: Set<GoalError>
        get() = if (original != null) {
            GoalRules.errors(if (draft.deadline == original.deadline) draft.copy(deadline = null) else draft, today)
        } else {
            GoalRules.errors(draft, today)
        }
    val duplicateName: Boolean get() = GoalRules.isDuplicateName(draft.name, others, original?.id)
    val canSave: Boolean get() = !loading && !saving && errors.isEmpty()

    /** Plan preview for the form; uses the net already earmarked when editing. */
    val plan: SavingPlan?
        get() {
            val target = GoalRules.parseTarget(draft.targetText) ?: return null
            return SavingPlanner.plan((target.dong - originalNet).coerceAtLeast(0), draft.deadline, today)
        }

    /** True when an edit changes what the planner suggests (SAV-02 asks to confirm these). */
    val planChanged: Boolean
        get() = original != null && (GoalRules.parseTarget(draft.targetText)?.dong != original.targetDong || draft.deadline != original.deadline)
}

class GoalEditViewModel(
    private val repository: SavingRepository,
    private val goalId: String?,
) : ViewModel() {
    private val _state = MutableStateFlow(GoalEditState(today = repository.today()))
    val state: StateFlow<GoalEditState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val goals = repository.observeGoals().first()
            val editing = goals.firstOrNull { it.goal.id == goalId }
            _state.update { current ->
                current.copy(
                    loading = false,
                    others = goals.map { it.goal },
                    original = editing?.goal,
                    originalNet = editing?.netDong ?: 0,
                    draft = editing?.goal?.let {
                        GoalDraft(it.name, it.targetDong.toString(), it.deadline, it.priority, it.iconKey)
                    } ?: current.draft,
                )
            }
        }
    }

    fun onChange(draft: GoalDraft) = _state.update {
        it.copy(draft = draft.copy(name = draft.name.take(GoalRules.MAX_NAME_CHARS + 10), targetText = draft.targetText.take(24)), showErrors = true, failed = false)
    }

    /** Deadline shortcut: months from today, with LocalDate rules (31/08 + 6 tháng = 28/02 or 29/02). */
    fun onDeadlineMonths(months: Long?) = _state.update {
        it.copy(draft = it.draft.copy(deadline = months?.let { m -> it.today.plusMonths(m) }), showErrors = true)
    }

    fun onSave() {
        val current = _state.value
        if (!current.canSave) {
            _state.update { it.copy(showErrors = true) }
            return
        }
        val valid = (
            if (current.original != null) GoalRules.validateEdit(current.draft, current.original.deadline, current.today)
            else GoalRules.validate(current.draft, current.today)
            ) ?: return
        _state.update { it.copy(saving = true, failed = false) }
        viewModelScope.launch {
            val savedId = try {
                if (current.original != null) {
                    if (repository.updateGoal(current.original.id, valid)) current.original.id else null
                } else {
                    repository.createGoal(valid)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            _state.update { it.copy(saving = false, failed = savedId == null, savedId = savedId) }
        }
    }

    companion object {
        fun factory(app: VocaMoneyApp, goalId: String?): ViewModelProvider.Factory = viewModelFactory {
            initializer { GoalEditViewModel(app.savingRepository, goalId) }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Goal detail with the allocation sheet (SAV-03, SAV-04, SAV-07)

data class MoveSheet(
    val kind: SavingEntryKind,
    val amountText: String = "",
    val date: LocalDate,
    val note: String = "",
    val operationKey: String,
    val busy: Boolean = false,
) {
    val amountDong: Long? get() = GoalRules.parseAmount(amountText)?.dong
}

sealed interface GoalMessage {
    data object Done : GoalMessage
    data object Already : GoalMessage
    data object Conflict : GoalMessage
    data object Failed : GoalMessage
    data class Rejected(val reason: SavingRejection, val netDong: Long) : GoalMessage
}

data class GoalDetailState(
    val loading: Boolean = true,
    val today: LocalDate,
    val goal: SavingGoal? = null,
    val entries: List<SavingEntryLine> = emptyList(),
    val sheet: MoveSheet? = null,
    val message: GoalMessage? = null,
    val busy: Boolean = false,
    val deleted: Boolean = false,
) {
    val net: Long get() = GoalProgress.net(entries)
    val progress: GoalProgress? get() = goal?.let { GoalProgress.of(it, net, today) }
    val plan: SavingPlan? get() = progress?.let { SavingPlanner.plan(it.remainingDong, goal?.deadline, today) }
    val reversedIds: Set<String> get() = entries.mapNotNullTo(mutableSetOf()) { it.reversalOf }

    fun canReverse(entry: SavingEntryLine): Boolean = goal != null && goal.lifecycle != GoalLifecycle.ARCHIVED &&
        entry.reversalOf == null && entry.id !in reversedIds &&
        !(entry.kind == SavingEntryKind.ALLOCATE && entry.amountDong > net) &&
        !(entry.kind == SavingEntryKind.RELEASE && goal.lifecycle == GoalLifecycle.PAUSED)

    /** What the net would be after the sheet's amount; null while the amount is invalid. */
    val previewNet: Long?
        get() {
            val s = sheet ?: return null
            val amount = s.amountDong ?: return null
            return if (s.kind == SavingEntryKind.ALLOCATE) net + amount else net - amount
        }
}

class GoalDetailViewModel(
    private val repository: SavingRepository,
    private val goalId: String,
    private val handle: SavedStateHandle,
    private val newKey: () -> String = { UUID.randomUUID().toString() },
) : ViewModel() {
    private val _state = MutableStateFlow(GoalDetailState(today = repository.today()))
    val state: StateFlow<GoalDetailState> = _state.asStateFlow()

    init {
        // A sheet open before process death comes back with the same key, so confirm writes once (AND-06).
        val savedKind = handle.get<String>(KEY_KIND)?.let { runCatching { SavingEntryKind.valueOf(it) }.getOrNull() }
        val savedKey = handle.get<String>(KEY_OP)
        if (savedKind != null && savedKey != null) {
            _state.update {
                it.copy(
                    sheet = MoveSheet(
                        kind = savedKind,
                        amountText = handle.get<String>(KEY_AMOUNT).orEmpty(),
                        date = handle.get<String>(KEY_DATE)?.let(LocalDate::parse) ?: it.today,
                        note = handle.get<String>(KEY_NOTE).orEmpty(),
                        operationKey = savedKey,
                    ),
                )
            }
        }
        viewModelScope.launch {
            combine(repository.observeGoal(goalId), repository.observeEntries(goalId)) { goal, entries -> goal to entries }
                .collect { (goal, entries) ->
                    _state.update { it.copy(loading = false, goal = goal, entries = entries, today = repository.today()) }
                }
        }
    }

    fun openSheet(kind: SavingEntryKind, amountDong: Long? = null) {
        val today = repository.today()
        val sheet = MoveSheet(kind = kind, amountText = amountDong?.toString().orEmpty(), date = today, operationKey = newKey())
        _state.update { it.copy(sheet = sheet, message = null) }
        persist(sheet)
    }

    fun onSheetChange(sheet: MoveSheet) {
        val current = _state.value.sheet ?: return
        if (current.busy) return
        // The key stays: it belongs to this sheet, not to its contents.
        val next = sheet.copy(operationKey = current.operationKey, kind = current.kind, amountText = sheet.amountText.take(24), note = sheet.note.take(GoalRules.MAX_NOTE_CHARS))
        _state.update { it.copy(sheet = next, message = null) }
        persist(next)
    }

    fun closeSheet() {
        if (_state.value.sheet?.busy == true) return
        _state.update { it.copy(sheet = null) }
        persist(null)
    }

    fun onConfirmMove() {
        val sheet = _state.value.sheet ?: return
        if (sheet.busy) return
        val amount = sheet.amountDong ?: return
        _state.update { it.copy(sheet = sheet.copy(busy = true)) }
        viewModelScope.launch {
            val request = MoveRequest(sheet.operationKey, goalId, sheet.kind, amount, sheet.date, sheet.note)
            val outcome = try {
                if (sheet.kind == SavingEntryKind.ALLOCATE) repository.allocate(request) else repository.release(request)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            val done = outcome is MoveOutcome.Done || outcome is MoveOutcome.AlreadyDone
            _state.update {
                it.copy(
                    sheet = if (done) null else sheet.copy(busy = false),
                    message = messageFor(outcome),
                )
            }
            if (done) persist(null)
        }
    }

    /** Writes a compensating entry; the original stays in the history. */
    fun onReverse(entryId: String) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            val outcome = try {
                repository.reverse(entryId, newKey())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            _state.update { it.copy(busy = false, message = messageFor(outcome)) }
        }
    }

    fun onPause() = lifecycle { repository.pause(goalId) }

    fun onResume() = lifecycle { repository.resume(goalId) }

    fun onArchive() = lifecycle {
        when (val rejection = repository.archive(goalId)) {
            null -> true
            else -> {
                _state.update { it.copy(message = GoalMessage.Rejected(rejection, it.net)) }
                true
            }
        }
    }

    fun onDelete() {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val rejection = try {
                repository.delete(goalId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SavingRejection.GOAL_NOT_FOUND
            }
            _state.update {
                it.copy(
                    busy = false,
                    deleted = rejection == null,
                    message = rejection?.let { r -> GoalMessage.Rejected(r, it.net) },
                )
            }
        }
    }

    private fun lifecycle(action: suspend () -> Boolean) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            val ok = try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
            _state.update { it.copy(busy = false, message = if (ok) it.message else GoalMessage.Failed) }
        }
    }

    private fun messageFor(outcome: MoveOutcome?): GoalMessage = when (outcome) {
        is MoveOutcome.Done -> GoalMessage.Done
        is MoveOutcome.AlreadyDone -> GoalMessage.Already
        MoveOutcome.Conflict -> GoalMessage.Conflict
        is MoveOutcome.Rejected -> GoalMessage.Rejected(outcome.reason, _state.value.net)
        null -> GoalMessage.Failed
    }

    private fun persist(sheet: MoveSheet?) {
        handle[KEY_KIND] = sheet?.kind?.name
        handle[KEY_OP] = sheet?.operationKey
        handle[KEY_AMOUNT] = sheet?.amountText
        handle[KEY_DATE] = sheet?.date?.toString()
        handle[KEY_NOTE] = sheet?.note
    }

    companion object {
        private const val KEY_KIND = "move_kind"
        private const val KEY_OP = "move_key"
        private const val KEY_AMOUNT = "move_amount"
        private const val KEY_DATE = "move_date"
        private const val KEY_NOTE = "move_note"

        fun factory(app: VocaMoneyApp, goalId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer { GoalDetailViewModel(app.savingRepository, goalId, createSavedStateHandle()) }
        }
    }
}
