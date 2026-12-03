package com.vocamoney.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.vocamoney.data.local.entity.VoiceSessionEntity

@Dao
interface VoiceSessionDao {
    /** Fails on a duplicate idempotency key instead of silently replacing (BR-04). */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(session: VoiceSessionEntity)

    /** Privacy retention: sentences are kept 30 days for the detail screen, then cleared (L6). */
    @Query(
        "UPDATE voice_sessions SET transcript = NULL, updated_at_utc = :now " +
            "WHERE transcript IS NOT NULL AND retention_expires_at IS NOT NULL AND retention_expires_at <= :now",
    )
    suspend fun clearExpiredTranscripts(now: Long): Int

    @Query("UPDATE voice_sessions SET transcript = NULL, updated_at_utc = :now WHERE transcript IS NOT NULL")
    suspend fun clearAllTranscripts(now: Long): Int

    @Query("DELETE FROM voice_sessions")
    suspend fun deleteAll()

    @Query("SELECT * FROM voice_sessions WHERE id = :id")
    suspend fun getById(id: String): VoiceSessionEntity?

    @Query("SELECT * FROM voice_sessions WHERE idempotency_key = :key LIMIT 1")
    suspend fun findByIdempotencyKey(key: String): VoiceSessionEntity?
}
