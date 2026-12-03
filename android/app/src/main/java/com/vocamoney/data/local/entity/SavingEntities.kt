package com.vocamoney.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.vocamoney.domain.model.EntrySource
import com.vocamoney.domain.saving.GoalLifecycle
import com.vocamoney.domain.saving.GoalPriority
import com.vocamoney.domain.saving.SavingEntryKind

/** A saving goal (schema v3, slice S1). Reached and overdue are derived, never stored. */
@Entity(tableName = "saving_goals")
data class SavingGoalEntity(
    @PrimaryKey val id: String,
    val name: String,
    @ColumnInfo(name = "target_vnd") val targetVnd: Long,
    /** ISO yyyy-MM-dd local date, or null for no deadline. */
    @ColumnInfo(name = "deadline_local") val deadlineLocal: String?,
    val priority: GoalPriority,
    @ColumnInfo(name = "icon_key") val iconKey: String,
    val lifecycle: GoalLifecycle,
    @ColumnInfo(name = "created_at_utc") val createdAtUtc: Long,
    @ColumnInfo(name = "updated_at_utc") val updatedAtUtc: Long,
)

/**
 * Append-only allocation or release. Corrections are reversal entries ([reversalOf], unique, so an
 * entry is reversed at most once). [operationKey] makes a retried confirm write one row (AC06).
 * These rows never touch ledger_entries (SAV-06).
 */
@Entity(
    tableName = "saving_entries",
    foreignKeys = [
        ForeignKey(entity = SavingGoalEntity::class, parentColumns = ["id"], childColumns = ["goal_id"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = VoiceSessionEntity::class, parentColumns = ["id"], childColumns = ["voice_session_id"], onDelete = ForeignKey.SET_NULL),
        ForeignKey(entity = SavingEntryEntity::class, parentColumns = ["id"], childColumns = ["reversal_of"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [
        Index(value = ["goal_id", "effective_local"]),
        Index(value = ["voice_session_id"]),
        Index(value = ["operation_key"], unique = true),
        Index(value = ["reversal_of"], unique = true),
    ],
)
data class SavingEntryEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "goal_id") val goalId: String,
    val kind: SavingEntryKind,
    @ColumnInfo(name = "amount_vnd") val amountVnd: Long,
    @ColumnInfo(name = "effective_local") val effectiveLocal: String,
    @ColumnInfo(name = "zone_id") val zoneId: String,
    val note: String?,
    val source: EntrySource,
    @ColumnInfo(name = "voice_session_id") val voiceSessionId: String?,
    @ColumnInfo(name = "operation_key") val operationKey: String,
    @ColumnInfo(name = "reversal_of") val reversalOf: String?,
    @ColumnInfo(name = "created_at_utc") val createdAtUtc: Long,
)
