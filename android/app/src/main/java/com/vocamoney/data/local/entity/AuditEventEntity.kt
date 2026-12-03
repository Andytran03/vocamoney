package com.vocamoney.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

enum class AuditAction { CREATE, UPDATE, DELETE, RESTORE }

/**
 * Append-only change log for ledger entries (LED-03, schema v2). Snapshots hold the money
 * fields only, never the transcript, so the log does not widen what is kept about speech.
 */
@Entity(tableName = "audit_events", indices = [Index("entity_id")])
data class AuditEventEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "entity_type") val entityType: String,
    @ColumnInfo(name = "entity_id") val entityId: String,
    val action: AuditAction,
    /** Short Vietnamese line for the detail screen, e.g. "Số tiền: 35.000 ₫ → 40.000 ₫". */
    val summary: String,
    @ColumnInfo(name = "before_json") val beforeJson: String?,
    @ColumnInfo(name = "after_json") val afterJson: String?,
    @ColumnInfo(name = "created_at_utc") val createdAtUtc: Long,
) {
    companion object {
        const val LEDGER_ENTRY = "LEDGER_ENTRY"
    }
}
