package com.vocamoney.data.ledger

import androidx.room.withTransaction
import com.vocamoney.data.local.VocaMoneyDatabase
import com.vocamoney.data.local.entity.LedgerEntryEntity
import com.vocamoney.data.local.entity.VoiceSessionEntity
import com.vocamoney.domain.ledger.HistoryLine
import com.vocamoney.domain.model.AmountVnd
import com.vocamoney.domain.model.EntrySource
import com.vocamoney.domain.model.EntryStatus
import com.vocamoney.domain.model.EntryType
import com.vocamoney.domain.model.PaymentMethod
import com.vocamoney.domain.model.VoiceSessionStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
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
)

sealed interface SaveOutcome {
    val sessionId: String
    val entryIds: List<String>

    data class Saved(override val sessionId: String, override val entryIds: List<String>) : SaveOutcome

    /** The same key was saved before; nothing new was written. */
    data class AlreadySaved(override val sessionId: String, override val entryIds: List<String>) : SaveOutcome
}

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
        return db.withTransaction {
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
                        linkedBankTransactionId = null,
                        idempotencyKey = request.idempotencyKey,
                        retentionExpiresAt = null,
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
                SaveOutcome.Saved(sessionId, entries.map { it.id })
            }
        }
    }

    /** Confirmed entries, newest first. Drafts never reach the ledger, so they never show here. */
    fun observeHistory(): Flow<List<HistoryLine>> = db.ledgerDao().observeConfirmed().map { rows ->
        rows.map { row ->
            HistoryLine(
                id = row.id,
                description = row.description,
                amountDong = row.amountVnd,
                type = row.type,
                categoryId = row.categoryId,
                paymentMethod = row.paymentMethod,
                source = row.source,
                occurredAtUtc = row.occurredAtUtc,
            )
        }
    }

    private companion object {
        const val MAX_ITEMS = 10
    }
}
