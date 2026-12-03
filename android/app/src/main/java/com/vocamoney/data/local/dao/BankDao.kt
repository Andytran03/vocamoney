package com.vocamoney.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.vocamoney.data.local.entity.BankEntryAllocationEntity
import com.vocamoney.data.local.entity.BankTransactionEntity
import com.vocamoney.data.local.entity.ProcessedNotificationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface BankDao {
    /** Returns -1 when the fingerprint is already there (BNK-05). */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTransaction(tx: BankTransactionEntity): Long

    @Query("SELECT * FROM bank_transactions WHERE id = :id")
    suspend fun getTransaction(id: String): BankTransactionEntity?

    @Query("SELECT * FROM bank_transactions WHERE id = :id")
    fun observeTransaction(id: String): Flow<BankTransactionEntity?>

    @Query("SELECT * FROM bank_transactions WHERE fingerprint = :fingerprint")
    suspend fun getByFingerprint(fingerprint: String): BankTransactionEntity?

    @Query("SELECT * FROM bank_transactions WHERE status = 'PENDING_REVIEW' ORDER BY received_at_utc DESC, rowid DESC")
    fun observePending(): Flow<List<BankTransactionEntity>>

    @Query("SELECT * FROM bank_transactions WHERE status = 'PENDING_REVIEW'")
    suspend fun pending(): List<BankTransactionEntity>

    /** Handled ones, newest first, so an ignore can be taken back. */
    @Query("SELECT * FROM bank_transactions WHERE status != 'PENDING_REVIEW' ORDER BY updated_at_utc DESC, rowid DESC LIMIT :limit")
    fun observeHandled(limit: Int): Flow<List<BankTransactionEntity>>

    @Query("UPDATE bank_transactions SET status = :to, updated_at_utc = :now WHERE id = :id AND status = :from")
    suspend fun moveStatus(id: String, from: String, to: String, now: Long): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAllocations(rows: List<BankEntryAllocationEntity>)

    @Query("SELECT * FROM bank_entry_allocations WHERE ledger_entry_id = :entryId")
    suspend fun allocationsForEntry(entryId: String): List<BankEntryAllocationEntity>

    @Query("SELECT * FROM bank_entry_allocations WHERE bank_transaction_id = :txId")
    suspend fun allocationsForTransaction(txId: String): List<BankEntryAllocationEntity>

    /** Confirmed ledger entries still paid by [txId], other than [exclude]. */
    @Query(
        "SELECT e.id FROM bank_entry_allocations a JOIN ledger_entries e ON e.id = a.ledger_entry_id " +
            "WHERE a.bank_transaction_id = :txId AND e.status = 'CONFIRMED' AND e.id NOT IN (:exclude)",
    )
    suspend fun confirmedEntries(txId: String, exclude: List<String>): List<String>

    @Query(
        "SELECT t.* FROM bank_transactions t JOIN bank_entry_allocations a ON a.bank_transaction_id = t.id " +
            "WHERE a.ledger_entry_id = :entryId LIMIT 1",
    )
    fun observeForEntry(entryId: String): Flow<BankTransactionEntity?>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun markProcessed(row: ProcessedNotificationEntity): Long

    @Query("DELETE FROM processed_notifications WHERE expires_at_utc < :now")
    suspend fun purgeProcessed(now: Long): Int

    @Query("DELETE FROM bank_entry_allocations")
    suspend fun deleteAllAllocations()

    @Query("DELETE FROM bank_transactions")
    suspend fun deleteAllTransactions()

    @Query("DELETE FROM processed_notifications")
    suspend fun deleteAllProcessed()
}
