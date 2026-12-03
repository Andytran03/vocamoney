package com.vocamoney.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.vocamoney.data.local.entity.SavingEntryEntity
import com.vocamoney.data.local.entity.SavingGoalEntity
import kotlinx.coroutines.flow.Flow

/** Net per goal, summed in SQL so the list does not load every entry. */
data class GoalNet(val goalId: String, val net: Long)

@Dao
interface SavingDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertGoal(goal: SavingGoalEntity)

    @Update
    suspend fun updateGoal(goal: SavingGoalEntity)

    @Query("DELETE FROM saving_goals WHERE id = :id")
    suspend fun deleteGoal(id: String)

    @Query("SELECT * FROM saving_goals WHERE id = :id")
    suspend fun getGoal(id: String): SavingGoalEntity?

    @Query("SELECT * FROM saving_goals WHERE id = :id")
    fun observeGoal(id: String): Flow<SavingGoalEntity?>

    @Query("SELECT * FROM saving_goals ORDER BY created_at_utc DESC, rowid DESC")
    fun observeGoals(): Flow<List<SavingGoalEntity>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEntry(entry: SavingEntryEntity)

    @Query("SELECT * FROM saving_entries WHERE id = :id")
    suspend fun getEntry(id: String): SavingEntryEntity?

    @Query("SELECT * FROM saving_entries WHERE operation_key = :key")
    suspend fun getEntryByKey(key: String): SavingEntryEntity?

    @Query("SELECT COUNT(*) FROM saving_entries WHERE reversal_of = :id")
    suspend fun reversalCount(id: String): Int

    @Query("SELECT COUNT(*) FROM saving_entries WHERE goal_id = :goalId")
    suspend fun entryCount(goalId: String): Int

    @Query(
        "SELECT COALESCE(SUM(CASE kind WHEN 'ALLOCATE' THEN amount_vnd ELSE -amount_vnd END), 0) " +
            "FROM saving_entries WHERE goal_id = :goalId",
    )
    suspend fun net(goalId: String): Long

    @Query(
        "SELECT goal_id AS goalId, SUM(CASE kind WHEN 'ALLOCATE' THEN amount_vnd ELSE -amount_vnd END) AS net " +
            "FROM saving_entries GROUP BY goal_id",
    )
    fun observeNets(): Flow<List<GoalNet>>

    @Query("SELECT * FROM saving_entries WHERE goal_id = :goalId ORDER BY effective_local DESC, created_at_utc DESC, rowid DESC")
    fun observeEntries(goalId: String): Flow<List<SavingEntryEntity>>

    @Query("SELECT * FROM saving_entries ORDER BY effective_local, created_at_utc, rowid")
    suspend fun allEntries(): List<SavingEntryEntity>

    @Query("SELECT * FROM saving_entries ORDER BY effective_local, created_at_utc, rowid")
    fun observeAllEntries(): Flow<List<SavingEntryEntity>>

    // Delete-all (Settings): entries first, reversals before the entries they point at.
    @Query("DELETE FROM saving_entries WHERE reversal_of IS NOT NULL")
    suspend fun deleteReversals()

    @Query("DELETE FROM saving_entries")
    suspend fun deleteEntries()

    @Query("DELETE FROM saving_goals")
    suspend fun deleteGoals()
}
