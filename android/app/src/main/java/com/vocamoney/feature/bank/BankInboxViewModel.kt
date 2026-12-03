package com.vocamoney.feature.bank

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vocamoney.VocaMoneyApp
import com.vocamoney.data.bank.BankPrefs
import com.vocamoney.data.bank.BankRepository
import com.vocamoney.data.bank.IngestOutcome
import com.vocamoney.data.ledger.SaveOutcome
import com.vocamoney.data.local.entity.BankTransactionEntity
import com.vocamoney.domain.bank.IgnoreReason
import com.vocamoney.domain.bank.MockBankAdapter
import com.vocamoney.domain.bank.RawBankNotification
import com.vocamoney.domain.model.EntryType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface InboxMessage {
    data class Imported(val count: Int) : InboxMessage
    data object Duplicate : InboxMessage
    data class Ignored(val reason: IgnoreReason) : InboxMessage
    data object Saved : InboxMessage
    data object AlreadyHandled : InboxMessage
    data object Failed : InboxMessage
}

/**
 * S09 bank inbox (L7). Each pending payment can be categorised by touch, described by voice
 * (L8), marked as an internal transfer, or ignored. Nothing nags: the list just waits (BNK-08).
 */
class BankInboxViewModel(
    private val bank: BankRepository,
    private val prefs: BankPrefs?,
    private val newKey: () -> String = { UUID.randomUUID().toString() },
) : ViewModel() {
    val pending: StateFlow<List<BankTransactionEntity>?> =
        bank.observePending().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val handled: StateFlow<List<BankTransactionEntity>> =
        bank.observeHandled().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _message = MutableStateFlow<InboxMessage?>(null)
    val message: StateFlow<InboxMessage?> = _message.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    /** One key per transaction and action, so a double tap writes once (LED-02). */
    private val keys = mutableMapOf<String, String>()
    private fun keyFor(id: String, action: String) = keys.getOrPut("$id/$action") { newKey() }

    /** True when the made-up source exists (debug builds) and the user turned it on. */
    val simulatorAvailable: Boolean
        get() = bank.sources.any { it.sourceId == MockBankAdapter.SOURCE_ID } &&
            prefs?.enabledSources?.contains(MockBankAdapter.SOURCE_ID) == true

    private var sample = 0

    /** Debug: delivers the next made-up notification, as the listener would (L9 adds the real one). */
    fun simulate(nowUtc: Long = System.currentTimeMillis()) = act {
        val text = MockBankSamples.next(sample++, nowUtc)
        when (val outcome = bank.ingest(RawBankNotification(MockBankAdapter.PACKAGE, "Ngân hàng Mẫu", text, nowUtc))) {
            is IngestOutcome.New -> InboxMessage.Imported(1)
            IngestOutcome.Duplicate -> InboxMessage.Duplicate
            is IngestOutcome.Ignored -> InboxMessage.Ignored(outcome.reason)
        }
    }

    fun categorize(tx: BankTransactionEntity, categoryId: String, type: EntryType?) = act {
        saved(bank.categorize(tx.id, categoryId, tx.counterparty.orEmpty(), keyFor(tx.id, "cat"), type))
    }

    fun markTransfer(tx: BankTransactionEntity) = act { saved(bank.markTransfer(tx.id, keyFor(tx.id, "transfer"))) }

    fun ignore(tx: BankTransactionEntity) = act { if (bank.ignore(tx.id)) null else InboxMessage.AlreadyHandled }

    fun restore(tx: BankTransactionEntity) = act { if (bank.restore(tx.id)) null else InboxMessage.AlreadyHandled }

    fun dismissMessage() {
        _message.value = null
    }

    private fun saved(outcome: SaveOutcome?): InboxMessage = when (outcome) {
        is SaveOutcome.Saved, is SaveOutcome.AlreadySaved -> InboxMessage.Saved
        is SaveOutcome.BankRefused -> InboxMessage.AlreadyHandled
        null -> InboxMessage.Failed
    }

    private fun act(block: suspend () -> InboxMessage?) {
        if (_busy.value) return
        _busy.value = true
        viewModelScope.launch {
            _message.value = try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                InboxMessage.Failed
            }
            _busy.value = false
        }
    }

    companion object {
        fun factory(app: VocaMoneyApp): ViewModelProvider.Factory = viewModelFactory {
            initializer { BankInboxViewModel(app.bankRepository, app.bankPrefs) }
        }
    }
}
