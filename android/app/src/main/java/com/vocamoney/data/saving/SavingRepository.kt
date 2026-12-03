package com.vocamoney.data.saving

import androidx.room.withTransaction
import com.vocamoney.data.local.VocaMoneyDatabase
import com.vocamoney.data.local.entity.SavingEntryEntity
import com.vocamoney.data.local.entity.SavingGoalEntity
import com.vocamoney.domain.model.EntrySource
import com.vocamoney.domain.saving.GoalLifecycle
import com.vocamoney.domain.saving.GoalProgress
import com.vocamoney.domain.saving.GoalRules
import com.vocamoney.domain.saving.SavingEntryKind
import com.vocamoney.domain.saving.SavingEntryLine
import com.vocamoney.domain.saving.SavingGoal
import com.vocamoney.domain.saving.SavingRejection
import com.vocamoney.domain.saving.SavingRules
import com.vocamoney.domain.saving.ValidGoal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/** One goal with its net, for the list and the Tổng quan card. */
data class GoalSummary(val goal: SavingGoal, val netDong: Long)

/**
 * One allocation or release the user confirmed. [operationKey] is made when the sheet opens,
 * so a double tap or a retry writes one row (AC06).
 */
data class MoveRequest(
    val operationKey: String,
    val goalId: String,
    val kind: SavingEntryKind,
    val amountDong: Long,
    val effective: LocalDate,
    val note: String?,
    val source: EntrySource = EntrySource.MANUAL,
    val voiceSessionId: String? = null,
)

sealed interface MoveOutcome {
    data class Done(val entryId: String) : MoveOutcome

    /** The same key was written before with the same payload; nothing new was written. */
    data class AlreadyDone(val entryId: String) : MoveOutcome

    /** The same key was used for a different payload. Nothing was written. */
    data object Conflict : MoveOutcome

    data class Rejected(val reason: SavingRejection) : MoveOutcome
}

/**
 * Tích lũy (slice S1). Earmarks live in their own tables and never touch the ledger (SAV-06).
 * Every check that depends on the current net runs inside the write transaction; Room
 * serialises writes, so two releases can never both pass (AC05).
 */
class SavingRepository(
    private val db: VocaMoneyDatabase,
    private val zone: ZoneId,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) {
    private val dao get() = db.savingDao()

    fun today(): LocalDate = Instant.ofEpochMilli(clock()).atZone(zone).toLocalDate()

    fun observeGoals(): Flow<List<GoalSummary>> = combine(dao.observeGoals(), dao.observeNets()) { goals, nets ->
        val byGoal = nets.associate { it.goalId to it.net }
        goals.map { GoalSummary(it.toDomain(), byGoal[it.id] ?: 0L) }
    }

    fun observeGoal(id: String): Flow<SavingGoal?> = dao.observeGoal(id).map { it?.toDomain() }

    fun observeEntries(goalId: String): Flow<List<SavingEntryLine>> = dao.observeEntries(goalId).map { rows -> rows.map { it.toDomain() } }

    suspend fun createGoal(goal: ValidGoal): String {
        val now = clock()
        val id = newId()
        dao.insertGoal(
            SavingGoalEntity(
                id = id,
                name = goal.name,
                targetVnd = goal.target.dong,
                deadlineLocal = goal.deadline?.toString(),
                priority = goal.priority,
                iconKey = goal.iconKey,
                lifecycle = GoalLifecycle.ACTIVE,
                createdAtUtc = now,
                updatedAtUtc = now,
            ),
        )
        return id
    }

    /** Edits never touch entries; reached/overdue follow from the new target (SAV-02). */
    suspend fun updateGoal(id: String, goal: ValidGoal): Boolean = db.withTransaction {
        val current = dao.getGoal(id) ?: return@withTransaction false
        if (current.lifecycle == GoalLifecycle.ARCHIVED) return@withTransaction false
        dao.updateGoal(
            current.copy(
                name = goal.name,
                targetVnd = goal.target.dong,
                deadlineLocal = goal.deadline?.toString(),
                priority = goal.priority,
                iconKey = goal.iconKey,
                updatedAtUtc = clock(),
            ),
        )
        true
    }

    suspend fun allocate(request: MoveRequest): MoveOutcome = move(request.copy(kind = SavingEntryKind.ALLOCATE))

    suspend fun release(request: MoveRequest): MoveOutcome = move(request.copy(kind = SavingEntryKind.RELEASE))

    private suspend fun move(request: MoveRequest): MoveOutcome = db.withTransaction {
        val note = GoalRules.cleanNote(request.note)
        dao.getEntryByKey(request.operationKey)?.let { existing ->
            val same = existing.goalId == request.goalId && existing.kind == request.kind &&
                existing.amountVnd == request.amountDong && existing.effectiveLocal == request.effective.toString() &&
                existing.note == note && existing.reversalOf == null
            return@withTransaction if (same) MoveOutcome.AlreadyDone(existing.id) else MoveOutcome.Conflict
        }
        val goal = dao.getGoal(request.goalId) ?: return@withTransaction MoveOutcome.Rejected(SavingRejection.GOAL_NOT_FOUND)
        SavingRules.checkMove(request.kind, request.amountDong, request.effective, today(), goal.lifecycle, dao.net(goal.id))
            ?.let { return@withTransaction MoveOutcome.Rejected(it) }
        val id = newId()
        dao.insertEntry(
            SavingEntryEntity(
                id = id,
                goalId = goal.id,
                kind = request.kind,
                amountVnd = request.amountDong,
                effectiveLocal = request.effective.toString(),
                zoneId = zone.id,
                note = note,
                source = request.source,
                voiceSessionId = request.voiceSessionId,
                operationKey = request.operationKey,
                reversalOf = null,
                createdAtUtc = clock(),
            ),
        )
        MoveOutcome.Done(id)
    }

    /**
     * Cancels an entry with a compensating entry of the opposite kind on the original date
     * (SAV-03): nothing is deleted, and an entry can be reversed once.
     */
    suspend fun reverse(entryId: String, operationKey: String): MoveOutcome = db.withTransaction {
        dao.getEntryByKey(operationKey)?.let { existing ->
            return@withTransaction if (existing.reversalOf == entryId) MoveOutcome.AlreadyDone(existing.id) else MoveOutcome.Conflict
        }
        val original = dao.getEntry(entryId)
        val goal = original?.let { dao.getGoal(it.goalId) }
        if (original == null || goal == null) return@withTransaction MoveOutcome.Rejected(SavingRejection.ENTRY_NOT_FOUND)
        SavingRules.checkReversal(original.toDomain(), dao.reversalCount(entryId) > 0, goal.lifecycle, dao.net(goal.id))
            ?.let { return@withTransaction MoveOutcome.Rejected(it) }
        val id = newId()
        dao.insertEntry(
            original.copy(
                id = id,
                kind = SavingRules.reversalKind(original.kind),
                note = null,
                source = EntrySource.MANUAL,
                voiceSessionId = null,
                operationKey = operationKey,
                reversalOf = original.id,
                createdAtUtc = clock(),
            ),
        )
        MoveOutcome.Done(id)
    }

    suspend fun pause(goalId: String): Boolean = setLifecycle(goalId, from = GoalLifecycle.ACTIVE, to = GoalLifecycle.PAUSED)

    suspend fun resume(goalId: String): Boolean = setLifecycle(goalId, from = GoalLifecycle.PAUSED, to = GoalLifecycle.ACTIVE)

    /** Archive only once nothing is earmarked; the screen offers "rút hết" first (AC07). */
    suspend fun archive(goalId: String): SavingRejection? = db.withTransaction {
        val goal = dao.getGoal(goalId) ?: return@withTransaction SavingRejection.GOAL_NOT_FOUND
        if (goal.lifecycle == GoalLifecycle.ARCHIVED) return@withTransaction null
        SavingRules.checkArchive(dao.net(goalId))?.let { return@withTransaction it }
        dao.updateGoal(goal.copy(lifecycle = GoalLifecycle.ARCHIVED, updatedAtUtc = clock()))
        null
    }

    /** A goal with entries is never hard-deleted; one without entries may be. */
    suspend fun delete(goalId: String): SavingRejection? = db.withTransaction {
        dao.getGoal(goalId) ?: return@withTransaction SavingRejection.GOAL_NOT_FOUND
        // A goal linked to a challenge is kept, like one with entries.
        SavingRules.checkDelete(dao.entryCount(goalId) + db.challengeDao().countForGoal(goalId))?.let { return@withTransaction it }
        dao.deleteGoal(goalId)
        null
    }

    suspend fun netOf(goalId: String): Long = dao.net(goalId)

    private suspend fun setLifecycle(goalId: String, from: GoalLifecycle, to: GoalLifecycle): Boolean = db.withTransaction {
        val goal = dao.getGoal(goalId) ?: return@withTransaction false
        if (goal.lifecycle != from) return@withTransaction false
        dao.updateGoal(goal.copy(lifecycle = to, updatedAtUtc = clock()))
        true
    }

    companion object {
        /** Total earmarked across goals, counted once however many challenges use it (AC16). */
        fun totalEarmarked(goals: List<GoalSummary>): Long = goals.fold(0L) { acc, g -> Math.addExact(acc, g.netDong.coerceAtLeast(0)) }

        fun progress(summary: GoalSummary, today: LocalDate): GoalProgress = GoalProgress.of(summary.goal, summary.netDong, today)
    }
}

internal fun SavingGoalEntity.toDomain() = SavingGoal(
    id = id,
    name = name,
    targetDong = targetVnd,
    deadline = deadlineLocal?.let(LocalDate::parse),
    priority = priority,
    iconKey = iconKey,
    lifecycle = lifecycle,
    createdAtUtc = createdAtUtc,
)

internal fun SavingEntryEntity.toDomain() = SavingEntryLine(
    id = id,
    goalId = goalId,
    kind = kind,
    amountDong = amountVnd,
    effectiveLocal = LocalDate.parse(effectiveLocal),
    note = note,
    source = source,
    reversalOf = reversalOf,
    createdAtUtc = createdAtUtc,
)
