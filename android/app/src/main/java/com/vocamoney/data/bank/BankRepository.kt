package com.vocamoney.data.bank

import androidx.room.withTransaction
import com.vocamoney.data.ledger.BankLink
import com.vocamoney.data.ledger.ConfirmedItem
import com.vocamoney.data.ledger.LedgerRepository
import com.vocamoney.data.ledger.SaveOutcome
import com.vocamoney.data.ledger.SaveRequest
import com.vocamoney.data.local.VocaMoneyDatabase
import com.vocamoney.data.local.entity.BankTransactionEntity
import com.vocamoney.data.local.entity.ProcessedNotificationEntity
import com.vocamoney.domain.bank.BankCandidate
import com.vocamoney.domain.bank.BankDirection
import com.vocamoney.domain.bank.BankIngest
import com.vocamoney.domain.bank.BankNotificationAdapter
import com.vocamoney.domain.bank.BankParse
import com.vocamoney.domain.bank.BankTxStatus
import com.vocamoney.domain.bank.BankVoice
import com.vocamoney.domain.bank.IgnoreReason
import com.vocamoney.domain.model.AmountVnd
import com.vocamoney.domain.model.CategorySeed
import com.vocamoney.domain.model.EntrySource
import com.vocamoney.domain.model.EntryType
import com.vocamoney.domain.model.PaymentMethod
import com.vocamoney.domain.bank.RawBankNotification
import kotlinx.coroutines.flow.Flow
import java.util.UUID

sealed interface IngestOutcome {
    data class New(val id: String) : IngestOutcome

    /** Already imported (same fingerprint) or the same notification delivered again (BNK-05). */
    data object Duplicate : IngestOutcome

    data class Ignored(val reason: IgnoreReason) : IngestOutcome
}

/** Which sources the user turned on. Off by default (BNK-01). */
interface BankSourcePrefs {
    val enabledSources: Set<String>
}

/**
 * Bank inbox (slice L7). Imports parsed notifications as PENDING_REVIEW and lets the user turn
 * each into ledger entries, a transfer, or ignore it. All ledger writes go through
 * [LedgerRepository.save] so a bank transaction is counted once, as its ledger entries (TC-07).
 * Turning a source off never deletes anything already confirmed (BR-14).
 */
class BankRepository(
    private val db: VocaMoneyDatabase,
    private val ledger: LedgerRepository,
    private val adapters: List<BankNotificationAdapter>,
    private val prefs: BankSourcePrefs,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) {
    private val dao get() = db.bankDao()

    val sources: List<BankNotificationAdapter> get() = adapters

    fun observePending(): Flow<List<BankTransactionEntity>> = dao.observePending()

    fun observeHandled(): Flow<List<BankTransactionEntity>> = dao.observeHandled(HANDLED_SHOWN)

    fun observeTransaction(id: String): Flow<BankTransactionEntity?> = dao.observeTransaction(id)

    fun observeForEntry(entryId: String): Flow<BankTransactionEntity?> = dao.observeForEntry(entryId)

    suspend fun get(id: String): BankTransactionEntity? = dao.getTransaction(id)

    /** Parses one notification and keeps only typed fields; the raw text is dropped here (INV-10). */
    suspend fun ingest(notification: RawBankNotification): IngestOutcome {
        val now = clock()
        val parsed = BankIngest.route(notification, adapters, prefs.enabledSources)
        if (parsed is BankParse.Ignored) return IngestOutcome.Ignored(parsed.reason)
        val tx = parsed as BankParse.Transaction
        return db.withTransaction {
            dao.purgeProcessed(now)
            val key = BankIngest.notificationKey(notification)
            if (dao.markProcessed(ProcessedNotificationEntity(key, now + PROCESSED_RETENTION_MILLIS)) == -1L) {
                return@withTransaction IngestOutcome.Duplicate
            }
            val id = newId()
            val inserted = dao.insertTransaction(
                BankTransactionEntity(
                    id = id,
                    sourceId = tx.sourceId,
                    sourcePackage = notification.packageName,
                    sourceReference = tx.reference,
                    direction = tx.direction,
                    amountVnd = tx.amountDong,
                    occurredAtUtc = tx.occurredAtUtc,
                    receivedAtUtc = notification.postedAtUtc,
                    counterparty = tx.counterparty,
                    status = BankTxStatus.PENDING_REVIEW,
                    fingerprint = BankIngest.fingerprint(tx, notification.postedAtUtc),
                    createdAtUtc = now,
                    updatedAtUtc = now,
                ),
            )
            if (inserted == -1L) IngestOutcome.Duplicate else IngestOutcome.New(id)
        }
    }

    /**
     * One tap in the inbox: the whole bank amount as one entry in [categoryId]. [type] is only
     * needed when the bank did not say in or out.
     */
    suspend fun categorize(id: String, categoryId: String, description: String, key: String, type: EntryType? = null): SaveOutcome? {
        val tx = dao.getTransaction(id) ?: return null
        val amount = tx.amountVnd?.let { AmountVnd.of(it) } ?: return null
        val entryType = type ?: if (tx.direction == BankDirection.UNKNOWN) return null else BankVoice.entryType(tx.direction)
        val item = ConfirmedItem(description.trim().ifBlank { tx.counterparty ?: "Giao dịch ngân hàng" }, amount, categoryId, entryType, PaymentMethod.BANK)
        return ledger.save(SaveRequest(key, "", INBOX_PROVIDER, EntrySource.BANK, occurredAt(tx), listOf(item), BankLink(id)))
    }

    /** Money between the user's own accounts: kept as a TRANSFER entry, never as spending (BR-06). */
    suspend fun markTransfer(id: String, key: String): SaveOutcome? {
        val tx = dao.getTransaction(id) ?: return null
        val amount = tx.amountVnd?.let { AmountVnd.of(it) } ?: return null
        val item = ConfirmedItem("Chuyển nội bộ", amount, CategorySeed.UNCATEGORIZED, EntryType.TRANSFER, PaymentMethod.BANK)
        return ledger.save(SaveRequest(key, "", INBOX_PROVIDER, EntrySource.BANK, occurredAt(tx), listOf(item), BankLink(id, BankTxStatus.TRANSFER)))
    }

    suspend fun ignore(id: String): Boolean =
        dao.moveStatus(id, BankTxStatus.PENDING_REVIEW.name, BankTxStatus.IGNORED.name, clock()) == 1

    /** Takes an ignore back. Linked ones are changed through their ledger entries instead. */
    suspend fun restore(id: String): Boolean =
        dao.moveStatus(id, BankTxStatus.IGNORED.name, BankTxStatus.PENDING_REVIEW.name, clock()) == 1

    /** Pending outflows for the voice matcher (L8). */
    suspend fun candidates(): List<BankCandidate> = dao.pending().map {
        BankCandidate(it.id, it.direction, it.amountVnd, it.occurredAtUtc ?: it.receivedAtUtc)
    }

    companion object {
        const val INBOX_PROVIDER = "bank-inbox"
        const val PROCESSED_RETENTION_MILLIS = 7L * 24 * 60 * 60 * 1000
        private const val HANDLED_SHOWN = 20

        fun occurredAt(tx: BankTransactionEntity): Long = tx.occurredAtUtc ?: tx.receivedAtUtc
    }
}
