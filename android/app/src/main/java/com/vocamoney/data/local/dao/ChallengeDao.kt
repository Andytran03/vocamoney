package com.vocamoney.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import com.vocamoney.data.local.entity.ChallengeDayEntity
import com.vocamoney.data.local.entity.ChallengeEnrollmentEntity
import com.vocamoney.data.local.entity.ChallengePauseEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ChallengeDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEnrollment(enrollment: ChallengeEnrollmentEntity)

    @Update
    suspend fun updateEnrollment(enrollment: ChallengeEnrollmentEntity)

    @Query("SELECT * FROM challenge_enrollments WHERE id = :id")
    suspend fun getEnrollment(id: String): ChallengeEnrollmentEntity?

    @Query("SELECT * FROM challenge_enrollments ORDER BY created_at_utc DESC, rowid DESC")
    suspend fun allEnrollments(): List<ChallengeEnrollmentEntity>

    @Query("SELECT * FROM challenge_enrollments ORDER BY created_at_utc DESC, rowid DESC")
    fun observeEnrollments(): Flow<List<ChallengeEnrollmentEntity>>

    @Query("SELECT COUNT(*) FROM challenge_enrollments WHERE template_code = :code AND lifecycle IN ('ACTIVE', 'PAUSED')")
    suspend fun openCount(code: String): Int

    @Query("SELECT COUNT(*) FROM challenge_enrollments WHERE goal_id = :goalId")
    suspend fun countForGoal(goalId: String): Int

    @Upsert
    suspend fun upsertDays(days: List<ChallengeDayEntity>)

    @Query("SELECT * FROM challenge_days WHERE enrollment_id = :id ORDER BY local_date")
    suspend fun days(id: String): List<ChallengeDayEntity>

    @Query("SELECT * FROM challenge_days")
    fun observeAllDays(): Flow<List<ChallengeDayEntity>>

    /** Days outside a window that shrank (for example after a resume) are dropped from the cache. */
    @Query("DELETE FROM challenge_days WHERE enrollment_id = :id AND local_date > :lastDay AND attested_at_utc IS NULL")
    suspend fun trimDays(id: String, lastDay: String)

    @Query("UPDATE challenge_days SET attested_at_utc = :at WHERE enrollment_id = :id AND local_date = :date")
    suspend fun setAttested(id: String, date: String, at: Long?): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPause(pause: ChallengePauseEntity)

    @Update
    suspend fun updatePause(pause: ChallengePauseEntity)

    @Query("DELETE FROM challenge_pauses WHERE id = :id")
    suspend fun deletePause(id: String)

    @Query("SELECT * FROM challenge_pauses WHERE enrollment_id = :id ORDER BY start_local")
    suspend fun pauses(id: String): List<ChallengePauseEntity>

    @Query("SELECT * FROM challenge_pauses")
    fun observeAllPauses(): Flow<List<ChallengePauseEntity>>

    @Query("DELETE FROM challenge_days")
    suspend fun deleteAllDays()

    @Query("DELETE FROM challenge_pauses")
    suspend fun deleteAllPauses()

    @Query("DELETE FROM challenge_enrollments")
    suspend fun deleteAllEnrollments()
}
