package com.vocamoney.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.vocamoney.data.local.entity.AuditEventEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AuditDao {
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAll(events: List<AuditEventEntity>)

    @Query("SELECT * FROM audit_events WHERE entity_id = :entityId ORDER BY created_at_utc, rowid")
    fun observeForEntity(entityId: String): Flow<List<AuditEventEntity>>

    @Query("DELETE FROM audit_events")
    suspend fun deleteAll()

    @Query("SELECT * FROM audit_events WHERE entity_id = :entityId ORDER BY created_at_utc, rowid")
    suspend fun getForEntity(entityId: String): List<AuditEventEntity>
}
