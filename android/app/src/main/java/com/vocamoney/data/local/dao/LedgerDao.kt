package com.vocamoney.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.vocamoney.data.local.entity.LedgerEntryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface LedgerDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(entries: List<LedgerEntryEntity>)

    @Query("SELECT * FROM ledger_entries WHERE status = 'CONFIRMED' ORDER BY occurred_at_utc DESC")
    fun observeConfirmed(): Flow<List<LedgerEntryEntity>>

    @Query("SELECT * FROM ledger_entries WHERE voice_session_id = :sessionId ORDER BY created_at_utc, id")
    suspend fun getBySession(sessionId: String): List<LedgerEntryEntity>

    @Query("DELETE FROM ledger_entries")
    suspend fun deleteAll()

    @Update
    suspend fun update(entry: LedgerEntryEntity)

    @Query("UPDATE ledger_entries SET status = :status, updated_at_utc = :now WHERE id = :id")
    suspend fun setStatus(id: String, status: String, now: Long)

    @Query("SELECT * FROM ledger_entries WHERE id = :id")
    fun observeById(id: String): Flow<LedgerEntryEntity?>

    @Query("SELECT * FROM ledger_entries WHERE id = :id")
    suspend fun getById(id: String): LedgerEntryEntity?
}
