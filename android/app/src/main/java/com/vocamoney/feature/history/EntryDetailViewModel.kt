package com.vocamoney.feature.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vocamoney.VocaMoneyApp
import com.vocamoney.data.ledger.ConfirmedItem
import com.vocamoney.data.ledger.EntryDetail
import com.vocamoney.data.ledger.LedgerRepository
import com.vocamoney.domain.ledger.EditableItem
import com.vocamoney.domain.model.CategorySeed
import com.vocamoney.domain.model.EntryStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EntryDetailState(
    val loading: Boolean = true,
    val detail: EntryDetail? = null,
    /** The form; null until the entry loads. Kept while the user edits even if the flow re-emits. */
    val edit: EditableItem? = null,
    val busy: Boolean = false,
    val savedMessage: Boolean = false,
    val failed: Boolean = false,
    val deleted: Boolean = false,
) {
    val original: EditableItem? get() = detail?.let { toEditable(it) }
    val changed: Boolean get() = edit != null && edit != original
    val canSave: Boolean get() = !busy && changed && edit?.isValid == true && detail?.status == EntryStatus.CONFIRMED
}

private fun toEditable(detail: EntryDetail) = EditableItem(
    description = detail.line.description,
    amountText = detail.line.amountDong.toString(),
    categoryId = detail.line.categoryId ?: CategorySeed.UNCATEGORIZED,
    type = detail.line.type,
    paymentMethod = detail.line.paymentMethod,
)

/** S09: one entry, editable, with its source and change log (LED-03, LED-06). */
class EntryDetailViewModel(
    private val entryId: String,
    private val repository: LedgerRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(EntryDetailState())
    val state: StateFlow<EntryDetailState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repository.observeEntry(entryId).collect { detail ->
                _state.update { current ->
                    val freshForm = detail?.let { toEditable(it) }
                    current.copy(
                        loading = false,
                        detail = detail,
                        // Keep the user's unsaved edits; otherwise follow the database.
                        edit = if (current.changed) current.edit else freshForm,
                    )
                }
            }
        }
    }

    fun onChange(item: EditableItem) = _state.update { it.copy(edit = item, savedMessage = false, failed = false) }

    fun onSave() {
        val current = _state.value
        if (!current.canSave) return
        val edit = current.edit ?: return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val ok = try {
                repository.update(
                    entryId,
                    ConfirmedItem(edit.description.trim(), edit.amount!!, edit.categoryId, edit.type, edit.paymentMethod),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
            _state.update {
                it.copy(
                    busy = false,
                    savedMessage = ok,
                    failed = !ok,
                    // Normalise to what was stored ("40k" -> "40000") so the form reads as unchanged.
                    edit = if (ok) edit.copy(description = edit.description.trim(), amountText = edit.amount!!.dong.toString()) else it.edit,
                )
            }
        }
    }

    /** Soft delete; history then offers "Hoàn tác". */
    fun onDelete() {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val removed = try {
                repository.delete(listOf(entryId))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            _state.update { it.copy(busy = false, deleted = removed.isNotEmpty(), failed = removed.isEmpty()) }
        }
    }

    companion object {
        fun factory(app: VocaMoneyApp, entryId: String): ViewModelProvider.Factory = viewModelFactory {
            initializer { EntryDetailViewModel(entryId, app.ledgerRepository) }
        }
    }
}
