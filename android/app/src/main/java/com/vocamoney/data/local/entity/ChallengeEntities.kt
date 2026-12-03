package com.vocamoney.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.vocamoney.domain.challenge.DayState
import com.vocamoney.domain.challenge.EnrollmentLifecycle

/**
 * One joined challenge (schema v4, slice S3). [ruleSnapshot] is JSON fixed at enrolment.
 * "One ACTIVE/PAUSED per template" is checked in the repository transaction, since Room cannot
 * declare a partial index.
 */
@Entity(
    tableName = "challenge_enrollments",
    foreignKeys = [
        ForeignKey(entity = SavingGoalEntity::class, parentColumns = ["id"], childColumns = ["goal_id"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index(value = ["goal_id"]), Index(value = ["template_code"])],
)
data class ChallengeEnrollmentEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "template_code") val templateCode: String,
    @ColumnInfo(name = "template_version") val templateVersion: Int,
    @ColumnInfo(name = "rule_snapshot") val ruleSnapshot: String,
    @ColumnInfo(name = "start_local") val startLocal: String,
    /** The end after pauses, refreshed on each evaluation. */
    @ColumnInfo(name = "end_local") val endLocal: String,
    @ColumnInfo(name = "zone_id") val zoneId: String,
    @ColumnInfo(name = "goal_id") val goalId: String?,
    val lifecycle: EnrollmentLifecycle,
    @ColumnInfo(name = "created_at_utc") val createdAtUtc: Long,
    @ColumnInfo(name = "updated_at_utc") val updatedAtUtc: Long,
)

/**
 * Day cache, rebuilt from the ledger, saving entries and attestations. Only [attestedAtUtc]
 * is the user's own input; a rebuild keeps it.
 */
@Entity(
    tableName = "challenge_days",
    primaryKeys = ["enrollment_id", "local_date"],
    foreignKeys = [
        ForeignKey(entity = ChallengeEnrollmentEntity::class, parentColumns = ["id"], childColumns = ["enrollment_id"], onDelete = ForeignKey.CASCADE),
    ],
)
data class ChallengeDayEntity(
    @ColumnInfo(name = "enrollment_id") val enrollmentId: String,
    @ColumnInfo(name = "local_date") val localDate: String,
    val state: DayState,
    @ColumnInfo(name = "measured_vnd") val measuredVnd: Long?,
    @ColumnInfo(name = "attested_at_utc") val attestedAtUtc: Long?,
    @ColumnInfo(name = "evaluated_at_utc") val evaluatedAtUtc: Long,
)

@Entity(
    tableName = "challenge_pauses",
    foreignKeys = [
        ForeignKey(entity = ChallengeEnrollmentEntity::class, parentColumns = ["id"], childColumns = ["enrollment_id"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index(value = ["enrollment_id"])],
)
data class ChallengePauseEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "enrollment_id") val enrollmentId: String,
    @ColumnInfo(name = "start_local") val startLocal: String,
    @ColumnInfo(name = "end_local") val endLocal: String?,
)
