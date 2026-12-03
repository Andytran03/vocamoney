package com.vocamoney.data.ledger

import androidx.room.withTransaction
import com.vocamoney.data.local.VocaMoneyDatabase
import com.vocamoney.data.local.entity.BankEntryAllocationEntity
import com.vocamoney.data.local.entity.LedgerEntryEntity
import com.vocamoney.data.local.entity.VoiceSessionEntity
import com.vocamoney.domain.bank.AllocationCheck
import com.vocamoney.domain.bank.BankAllocation
import com.vocamoney.domain.bank.BankTxStatus
import com.vocamoney.domain.ledger.CsvExport
import com.vocamoney.domain.ledger.HistoryLine
import com.vocamoney.domain.model.AmountVnd
import com.vocamoney.domain.model.EntrySource
import com.vocamoney.domain.model.EntryStatus
import com.vocamoney.domain.model.EntryType
import com.vocamoney.domain.model.PaymentMethod
import com.vocamoney.domain.model.VoiceSessionStatus
import com.vocamoney.data.local.entity.AuditAction
import com.vocamoney.data.local.entity.AuditEventEntity
import com.vocamoney.domain.model.CategorySeed
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import java.time.ZoneId
import java.util.UUID

/** One confirmed row from the preview. */
data class ConfirmedItem(
    val description: String,
    val amount: AmountVnd,
    val categoryId: String,
    val type: EntryType,
    val paymentMethod: PaymentMethod,
)

/**
 * What the user confirmed in one preview. The [idempotencyKey] is made when the draft is
 * created, so pressing "Lưu" twice or retrying after a crash writes once (LED-02, BR-04).
 */
data class SaveRequest(
    val idempotencyKey: String,
    val transcript: String,
    /** "typed", "simulated-debug", later "android-speech". */
    val recognizerProvider: String,
    val source: EntrySource,
    val occurredAtUtc: Long,
    val items: List<ConfirmedItem>,
    /** L7–L8: the bank transaction these rows pay for. Linked in the same transaction. */
    val bankLink: BankLink? = null,
)

/**
 * Ties a save to one bank transaction. The rows must add up to the bank amount, or less when
 * the user accepted the visible difference; never more (BR-05). [markAs] is LINKED or TRANSFER.
 */
data class BankLink(
    val transactionId: String,
    val markAs: BankTxStatus = BankTxStatus.LINKED,
    val allowUnallocated: Boolean = false,
)

enum class BankRefusal {
    /** Gone, or someone already handled it (e.g. linked from another screen). */
    NOT_PENDING,

    /** The bank did not give an amount, so nothing can be allocated against it. */
    NO_AMOUNT,

    /** The rows add up to more than the bank amount, or less without the user's OK. */
    NOT_BALANCED,
}

sealed interface SaveOutcome {
    val sessionId: String
    val entryIds: List<String>

    data class Saved(override val sessionId: String, override val entryIds: List<String>) : SaveOutcome

    /** The same key was saved before; nothing new was written. */
    data class AlreadySaved(override val sessionId: String, override val entryIds: List<String>) : SaveOutcome

    /** Nothing was written: the bank link did not hold (L7–L8). */
    data class BankRefused(val reason: BankRefusal) : SaveOutcome {
        override val sessionId: String get() = ""
        override val entryIds: List<String> get() = emptyList()
    }
}

/** Thrown inside the transaction so nothing is kept; turned into [SaveOutcome.BankRefused]. */
private class BankRefusedException(val reason: BankRefusal) : Exception()

/** The only writer of the ledger in L1. Reads only confirmed entries for history and totals. */
class LedgerRepository(
    private val db: VocaMoneyDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) {
    /**
     * Writes the voice session and all its entries in one transaction: all or nothing (LED-01).
     * A batch of several items shares one batch ID.
     */
    suspend fun save(request: SaveRequest): SaveOutcome {
        require(request.items.isNotEmpty()) { "nothing to save" }
        require(request.items.size <= MAX_ITEMS) { "too many items" }
        return try {
            saveInTransaction(request)
        } catch (e: BankRefusedException) {
            SaveOutcome.BankRefused(e.reason)
        }
    }

    private suspend fun saveInTransaction(request: SaveRequest): SaveOutcome =
        db.withTransaction {
            val sessions = db.voiceSessionDao()
            val ledger = db.ledgerDao()
            val existing = sessions.findByIdempotencyKey(request.idempotencyKey)
            if (existing != null) {
                SaveOutcome.AlreadySaved(existing.id, ledger.getBySession(existing.id).map { it.id })
            } else {
                val now = clock()
                val sessionId = newId()
                sessions.insert(
                    VoiceSessionEntity(
                        id = sessionId,
                        createdAtUtc = now,
                        updatedAtUtc = now,
                        status = VoiceSessionStatus.SAVED,
                        transcript = request.transcript,
                        recognizerProvider = request.recognizerProvider,
                        errorCode = null,
                        linkedBankTransactionId = request.bankLink?.transactionId,
                        idempotencyKey = request.idempotencyKey,
                        retentionExpiresAt = now + TRANSCRIPT_RETENTION_MILLIS,
                    ),
                )
                val batchId = if (request.items.size > 1) newId() else null
                val entries = request.items.map { item ->
                    LedgerEntryEntity(
                        id = newId(),
                        batchId = batchId,
                        voiceSessionId = sessionId,
                        type = item.type,
                        amountVnd = item.amount.dong,
                        categoryId = item.categoryId,
                        description = item.description.trim(),
                        note = null,
                        paymentMethod = item.paymentMethod,
                        occurredAtUtc = request.occurredAtUtc,
                        status = EntryStatus.CONFIRMED,
                        source = request.source,
                        createdAtUtc = now,
                        updatedAtUtc = now,
                    )
                }
                ledger.insertAll(entries)
                request.bankLink?.let { link(it, entries, now) }
                db.auditDao().insertAll(entries.map { audit(it.id, AuditAction.CREATE, "Tạo: ${describe(it)}", null, it, now) })
                SaveOutcome.Saved(sessionId, entries.map { it.id })
            }
        }

    /** Checks and writes the bank allocations; any refusal rolls the whole save back. */
    private suspend fun link(link: BankLink, entries: List<LedgerEntryEntity>, now: Long) {
        val bank = db.bankDao()
        val tx = bank.getTransaction(link.transactionId)
        if (tx == null || tx.status != BankTxStatus.PENDING_REVIEW) throw BankRefusedException(BankRefusal.NOT_PENDING)
        val amount = tx.amountVnd ?: throw BankRefusedException(BankRefusal.NO_AMOUNT)
        when (BankAllocation.check(amount, entries.map { it.amountVnd })) {
            AllocationCheck.Balanced -> Unit
            is AllocationCheck.Unallocated -> if (!link.allowUnallocated) throw BankRefusedException(BankRefusal.NOT_BALANCED)
            else -> throw BankRefusedException(BankRefusal.NOT_BALANCED)
        }
        bank.insertAllocations(entries.map { BankEntryAllocationEntity(newId(), tx.id, it.id, it.amountVnd) })
        if (bank.moveStatus(tx.id, BankTxStatus.PENDING_REVIEW.name, link.markAs.name, now) != 1) {
            throw BankRefusedException(BankRefusal.NOT_PENDING)
        }
    }

    /**
     * Edits a confirmed entry and logs what changed (LED-03). Returns false when the entry is
     * gone or no longer confirmed, so a stale screen cannot resurrect it.
     */
    suspend fun update(id: String, item: ConfirmedItem): Boolean = db.withTransaction {
        val ledger = db.ledgerDao()
        val before = ledger.getById(id)
        if (before == null || before.status != EntryStatus.CONFIRMED) {
            false
        } else {
            val after = before.copy(
                description = item.description.trim(),
                amountVnd = item.amount.dong,
                categoryId = item.categoryId,
                type = item.type,
                paymentMethod = item.paymentMethod,
                updatedAtUtc = clock(),
            )
            val changes = changeSummary(before, after)
            if (changes.isNotEmpty()) {
                ledger.update(after)
                db.auditDao().insertAll(listOf(audit(id, AuditAction.UPDATE, changes, before, after, after.updatedAtUtc)))
            }
            true
        }
    }

    /** Soft delete: the row stays for the audit trail and undo, but leaves history and totals. */
    suspend fun delete(ids: List<String>): List<String> = setStatus(ids, EntryStatus.CONFIRMED, EntryStatus.DELETED, AuditAction.DELETE, "Xóa")
        .also { deleted -> if (deleted.isNotEmpty()) _lastDeletion.value = deleted }

    /** Undo of [delete]. */
    suspend fun restore(ids: List<String>): List<String> = setStatus(ids, EntryStatus.DELETED, EntryStatus.CONFIRMED, AuditAction.RESTORE, "Khôi phục")
        .also { if (_lastDeletion.value == ids) _lastDeletion.value = null }

    /** The most recent deletion, for the "Hoàn tác" banner in history. */
    val lastDeletion: StateFlow<List<String>?> get() = _lastDeletion.asStateFlow()
    private val _lastDeletion = MutableStateFlow<List<String>?>(null)

    fun dismissLastDeletion() {
        _lastDeletion.value = null
    }

    private suspend fun setStatus(
        ids: List<String>,
        from: EntryStatus,
        to: EntryStatus,
        action: AuditAction,
        verb: String,
    ): List<String> = db.withTransaction {
        val ledger = db.ledgerDao()
        val now = clock()
        val bank = db.bankDao()
        val touchedTx = mutableSetOf<String>()
        val changed = ids.mapNotNull { id ->
            val entry = ledger.getById(id)?.takeIf { it.status == from } ?: return@mapNotNull null
            val txIds = bank.allocationsForEntry(id).map { it.bankTransactionId }
            // A bank payment that was linked again after this delete would be counted twice: keep it deleted.
            if (to == EntryStatus.CONFIRMED && txIds.any { tx -> bank.confirmedEntries(tx, ids).isNotEmpty() }) return@mapNotNull null
            touchedTx += txIds
            ledger.setStatus(id, to.name, now)
            audit(id, action, "$verb: ${describe(entry)}", entry, entry.copy(status = to, updatedAtUtc = now), now)
        }
        touchedTx.forEach { syncBankStatus(it, now) }
        db.auditDao().insertAll(changed)
        changed.map { it.entityId }
    }

    /**
     * A bank payment whose entries were all deleted goes back to the inbox; restoring them takes
     * it out again. So deleting never loses the payment and never counts it twice.
     */
    private suspend fun syncBankStatus(txId: String, now: Long) {
        val bank = db.bankDao()
        val tx = bank.getTransaction(txId) ?: return
        val confirmed = bank.confirmedEntries(txId, emptyList())
        when {
            confirmed.isEmpty() && (tx.status == BankTxStatus.LINKED || tx.status == BankTxStatus.TRANSFER) ->
                bank.moveStatus(txId, tx.status.name, BankTxStatus.PENDING_REVIEW.name, now)
            confirmed.isNotEmpty() && tx.status == BankTxStatus.PENDING_REVIEW -> {
                val transfer = confirmed.all { db.ledgerDao().getById(it)?.type == EntryType.TRANSFER }
                bank.moveStatus(txId, tx.status.name, (if (transfer) BankTxStatus.TRANSFER else BankTxStatus.LINKED).name, now)
            }
        }
    }

    /** Clears sentences older than the retention period. Called when the app starts (L6). */
    suspend fun clearExpiredTranscripts(): Int = db.voiceSessionDao().clearExpiredTranscripts(clock())

    /** "Xóa các câu gốc": entries stay, the spoken or typed sentences go. */
    suspend fun clearAllTranscripts(): Int = db.voiceSessionDao().clearAllTranscripts(clock())

    /**
     * "Xóa toàn bộ dữ liệu": every entry, sentence and log row, every saving goal (S1), challenge (S3) and bank transaction (L7).
     * Categories stay (they are the app's).
     */
    suspend fun deleteAllData() {
        db.withTransaction {
            db.bankDao().deleteAllAllocations()
            db.bankDao().deleteAllTransactions()
            db.bankDao().deleteAllProcessed()
            db.challengeDao().deleteAllDays()
            db.challengeDao().deleteAllPauses()
            db.challengeDao().deleteAllEnrollments()
            db.savingDao().deleteReversals()
            db.savingDao().deleteEntries()
            db.savingDao().deleteGoals()
            db.ledgerDao().deleteAll()
            db.auditDao().deleteAll()
            db.voiceSessionDao().deleteAll()
        }
        _lastDeletion.value = null
    }

    /** CSV of confirmed entries for the user's own records. */
    suspend fun exportCsv(zone: ZoneId): ExportResult {
        val lines = observeHistory().first()
        return ExportResult(CsvExport.build(lines, zone), lines.size)
    }

    /** One entry with where it came from (LED-06) and its change log. */
    fun observeEntry(id: String): Flow<EntryDetail?> = combine(
        db.ledgerDao().observeById(id),
        db.auditDao().observeForEntity(id),
    ) { entry, events -> entry to events }
        .map { (entry, events) ->
            entry?.let {
                val transcript = it.voiceSessionId?.let { sid -> db.voiceSessionDao().getById(sid)?.transcript }
                EntryDetail(it.toLine(), it.status, transcript, events.map { e -> AuditLine(e.action, e.summary, e.createdAtUtc) })
            }
        }

    private fun audit(
        entityId: String,
        action: AuditAction,
        summary: String,
        before: LedgerEntryEntity?,
        after: LedgerEntryEntity?,
        at: Long,
    ) = AuditEventEntity(
        id = newId(),
        entityType = AuditEventEntity.LEDGER_ENTRY,
        entityId = entityId,
        action = action,
        summary = summary,
        beforeJson = before?.let { snapshot(it) },
        afterJson = after?.let { snapshot(it) },
        createdAtUtc = at,
    )

    /** Confirmed entries, newest first. Drafts never reach the ledger, so they never show here. */
    fun observeHistory(): Flow<List<HistoryLine>> = db.ledgerDao().observeConfirmed().map { rows -> rows.map { it.toLine() } }

    private companion object {
        const val MAX_ITEMS = 10

        /** 30 days, then the sentence text is cleared; the entry itself stays. */
        const val TRANSCRIPT_RETENTION_MILLIS = 30L * 24 * 60 * 60 * 1000

        fun describe(entry: LedgerEntryEntity): String = "${entry.description}, ${formatDong(entry.amountVnd)}"

        fun formatDong(dong: Long): String = AmountVnd.of(dong)?.format() ?: "$dong ₫"

        /** Money fields only; the transcript is never copied into the log. */
        fun snapshot(entry: LedgerEntryEntity): String = JSONObject()
            .put("description", entry.description)
            .put("amount_vnd", entry.amountVnd)
            .put("category_id", entry.categoryId ?: JSONObject.NULL)
            .put("type", entry.type.name)
            .put("payment_method", entry.paymentMethod.name)
            .put("status", entry.status.name)
            .toString()

        fun changeSummary(before: LedgerEntryEntity, after: LedgerEntryEntity): String = buildList {
            if (before.description != after.description) add("Mô tả: ${before.description} → ${after.description}")
            if (before.amountVnd != after.amountVnd) add("Số tiền: ${formatDong(before.amountVnd)} → ${formatDong(after.amountVnd)}")
            if (before.categoryId != after.categoryId) add("Danh mục: ${categoryName(before.categoryId)} → ${categoryName(after.categoryId)}")
            if (before.paymentMethod != after.paymentMethod) add("Thanh toán: ${paymentName(before.paymentMethod)} → ${paymentName(after.paymentMethod)}")
        }.joinToString("; ")

        fun categoryName(id: String?): String = id?.let { CategorySeed.find(it) }?.let {
            if (it.nameVi == "Khác") "${it.parentNameVi} khác" else it.nameVi
        } ?: "Chưa phân loại"

        fun paymentName(method: PaymentMethod): String = when (method) {
            PaymentMethod.CASH -> "Tiền mặt"
            PaymentMethod.BANK -> "Chuyển khoản, thẻ"
            PaymentMethod.OTHER -> "Ví điện tử, khác"
            PaymentMethod.UNKNOWN -> "Chưa rõ"
        }

        fun LedgerEntryEntity.toLine() = HistoryLine(
            id = id,
            description = description,
            amountDong = amountVnd,
            type = type,
            categoryId = categoryId,
            paymentMethod = paymentMethod,
            source = source,
            occurredAtUtc = occurredAtUtc,
        )
    }
}

data class ExportResult(val csv: String, val count: Int)

data class AuditLine(val action: AuditAction, val summary: String, val atUtc: Long)

data class EntryDetail(
    val line: HistoryLine,
    val status: EntryStatus,
    /** What was said or typed, when the entry came from a sentence. */
    val transcript: String?,
    val changes: List<AuditLine>,
)
