package com.vocamoney.data.challenge

import androidx.room.withTransaction
import com.vocamoney.data.local.VocaMoneyDatabase
import com.vocamoney.data.local.entity.ChallengeDayEntity
import com.vocamoney.data.local.entity.ChallengeEnrollmentEntity
import com.vocamoney.data.local.entity.ChallengePauseEntity
import com.vocamoney.domain.challenge.AllocationFact
import com.vocamoney.domain.challenge.ChallengeEvaluator
import com.vocamoney.domain.challenge.ChallengeSnapshot
import com.vocamoney.domain.challenge.ChallengeTemplate
import com.vocamoney.domain.challenge.EnrollmentLifecycle
import com.vocamoney.domain.challenge.Evaluation
import com.vocamoney.domain.challenge.ExpenseFact
import com.vocamoney.domain.challenge.PauseRange
import com.vocamoney.domain.challenge.RuleType
import com.vocamoney.domain.model.EntryType
import com.vocamoney.domain.saving.GoalLifecycle
import com.vocamoney.domain.saving.SavingEntryKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

/** One enrolment with its live evaluation, for the list and the detail screen. */
data class EnrollmentView(
    val id: String,
    val snapshot: ChallengeSnapshot,
    val storedLifecycle: EnrollmentLifecycle,
    val evaluation: Evaluation,
    val goalName: String?,
    val goalLifecycle: GoalLifecycle?,
    /** A selected category that no longer exists (AC29). */
    val missingCategories: List<String>,
) {
    val isOpen: Boolean get() = evaluation.lifecycle == EnrollmentLifecycle.ACTIVE || evaluation.lifecycle == EnrollmentLifecycle.PAUSED
}

enum class EnrollError { ALREADY_JOINED, GOAL_NOT_ACTIVE, INVALID_TARGET, NO_CATEGORY }

sealed interface EnrollResult {
    data class Joined(val id: String) : EnrollResult
    data class Refused(val error: EnrollError) : EnrollResult
}

/**
 * Challenges (slice S3). Every view is evaluated from authoritative data: confirmed ledger
 * entries, saving entries and the user's attestations (spec §4 "Recompute"). The stored day
 * cache and lifecycle are refreshed on each challenge action and when the app comes to the
 * foreground; a challenge never writes money anywhere.
 */
class ChallengeRepository(
    private val db: VocaMoneyDatabase,
    private val zone: ZoneId,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { UUID.randomUUID().toString() },
) {
    private val dao get() = db.challengeDao()

    fun today(): LocalDate = Instant.ofEpochMilli(clock()).atZone(zone).toLocalDate()

    fun observeEnrollments(): Flow<List<EnrollmentView>> = combine(
        dao.observeEnrollments(),
        dao.observeAllDays(),
        dao.observeAllPauses(),
        db.ledgerDao().observeConfirmed(),
        combine(db.savingDao().observeAllEntries(), db.savingDao().observeGoals(), db.categoryDao().observeIds()) { a, b, c -> Triple(a, b, c) },
    ) { enrollments, days, pauses, ledger, (entries, goals, categoryIds) ->
        val today = today()
        val goalById = goals.associateBy { it.id }
        val categories = categoryIds.toSet()
        enrollments.map { e ->
            val snapshot = decode(e.ruleSnapshot)
            val evaluation = evaluate(
                snapshot,
                pauses.filter { it.enrollmentId == e.id },
                days.filter { it.enrollmentId == e.id && it.attestedAtUtc != null },
                ledger.map { it.toLineFacts() },
                entries.map { AllocationFact(LocalDate.parse(it.effectiveLocal), it.goalId, if (it.kind == SavingEntryKind.ALLOCATE) it.amountVnd else -it.amountVnd, it.reversalOf != null) },
                today,
                quit = e.lifecycle == EnrollmentLifecycle.QUIT,
            )
            val goal = e.goalId?.let { goalById[it] }
            EnrollmentView(
                id = e.id,
                snapshot = snapshot,
                storedLifecycle = e.lifecycle,
                evaluation = evaluation,
                goalName = goal?.name,
                goalLifecycle = goal?.lifecycle,
                missingCategories = (snapshot.categoryIds + snapshot.excludedCategoryIds).filter { it !in categories },
            )
        }
    }

    /**
     * Joins a template after the user reviewed the exact dates. One open enrolment per template;
     * different templates may run together. A paused or archived goal cannot be linked.
     */
    suspend fun enroll(
        template: ChallengeTemplate,
        dailyTargetDong: Long? = null,
        capDong: Long? = null,
        categoryIds: List<String> = emptyList(),
        excludedCategoryIds: List<String> = emptyList(),
        goalId: String? = null,
    ): EnrollResult {
        reevaluateAll()
        return db.withTransaction {
            if (dao.openCount(template.code) > 0) return@withTransaction EnrollResult.Refused(EnrollError.ALREADY_JOINED)
            when (template.ruleType) {
                RuleType.DAILY_ALLOCATION -> if (dailyTargetDong == null || dailyTargetDong <= 0) return@withTransaction EnrollResult.Refused(EnrollError.INVALID_TARGET)
                RuleType.CATEGORY_SPEND_LIMIT -> {
                    if (capDong == null || capDong <= 0) return@withTransaction EnrollResult.Refused(EnrollError.INVALID_TARGET)
                    if (categoryIds.isEmpty()) return@withTransaction EnrollResult.Refused(EnrollError.NO_CATEGORY)
                }
                RuleType.NO_DISCRETIONARY_SPEND -> Unit
            }
            if (goalId != null) {
                val goal = db.savingDao().getGoal(goalId)
                if (goal == null || goal.lifecycle != GoalLifecycle.ACTIVE) return@withTransaction EnrollResult.Refused(EnrollError.GOAL_NOT_ACTIVE)
            }
            val snapshot = ChallengeEvaluator.snapshotFor(
                template, today(), zone.id,
                dailyTargetDong = dailyTargetDong.takeIf { template.ruleType == RuleType.DAILY_ALLOCATION },
                capDong = capDong.takeIf { template.ruleType == RuleType.CATEGORY_SPEND_LIMIT },
                categoryIds = categoryIds.takeIf { template.ruleType == RuleType.CATEGORY_SPEND_LIMIT }.orEmpty(),
                excludedCategoryIds = excludedCategoryIds.takeIf { template.ruleType == RuleType.NO_DISCRETIONARY_SPEND }.orEmpty(),
                goalId = goalId.takeIf { template.ruleType == RuleType.DAILY_ALLOCATION },
            )
            val now = clock()
            val id = newId()
            dao.insertEnrollment(
                ChallengeEnrollmentEntity(
                    id = id,
                    templateCode = template.code,
                    templateVersion = template.version,
                    ruleSnapshot = encode(snapshot),
                    startLocal = snapshot.start.toString(),
                    endLocal = snapshot.plannedEnd.toString(),
                    zoneId = snapshot.zoneId,
                    goalId = snapshot.goalId,
                    lifecycle = EnrollmentLifecycle.ACTIVE,
                    createdAtUtc = now,
                    updatedAtUtc = now,
                ),
            )
            reevaluate(id)
            EnrollResult.Joined(id)
        }
    }

    /**
     * "Hôm đó tôi không chi gì" for a closed NO_SPEND day, or "đã ghi đủ" on the last day of a
     * cap. Allowed until the end + 1 day. [value] false takes it back.
     */
    suspend fun attest(enrollmentId: String, date: LocalDate, value: Boolean = true): Boolean = db.withTransaction {
        val e = dao.getEnrollment(enrollmentId) ?: return@withTransaction false
        if (e.lifecycle == EnrollmentLifecycle.QUIT) return@withTransaction false
        val today = today()
        val end = LocalDate.parse(e.endLocal)
        if (!date.isBefore(today) && date != end) return@withTransaction false
        if (today.isAfter(end.plusDays(1))) return@withTransaction false
        reevaluate(enrollmentId)
        val changed = dao.setAttested(enrollmentId, date.toString(), if (value) clock() else null) > 0
        reevaluate(enrollmentId)
        changed
    }

    /** Takes effect the next local day; today is still evaluated (spec §4). */
    suspend fun pause(enrollmentId: String): Boolean = db.withTransaction {
        val e = dao.getEnrollment(enrollmentId) ?: return@withTransaction false
        if (e.lifecycle != EnrollmentLifecycle.ACTIVE) return@withTransaction false
        if (dao.pauses(enrollmentId).any { it.endLocal == null }) return@withTransaction false
        dao.insertPause(ChallengePauseEntity(newId(), enrollmentId, today().plusDays(1).toString(), null))
        reevaluate(enrollmentId)
        true
    }

    /** Ends the open pause yesterday; the end date moves back by the paused days. */
    suspend fun resume(enrollmentId: String): Boolean = db.withTransaction {
        val open = dao.pauses(enrollmentId).firstOrNull { it.endLocal == null } ?: return@withTransaction false
        val start = LocalDate.parse(open.startLocal)
        val lastPaused = today().minusDays(1)
        if (lastPaused.isBefore(start)) dao.deletePause(open.id) else dao.updatePause(open.copy(endLocal = lastPaused.toString()))
        reevaluate(enrollmentId)
        true
    }

    /** Ends the enrolment; its history stays. No money moves (AC18). */
    suspend fun quit(enrollmentId: String): Boolean = db.withTransaction {
        val e = dao.getEnrollment(enrollmentId) ?: return@withTransaction false
        if (e.lifecycle == EnrollmentLifecycle.QUIT) return@withTransaction false
        dao.updateEnrollment(e.copy(lifecycle = EnrollmentLifecycle.QUIT, updatedAtUtc = clock()))
        true
    }

    /** AC28: a SAVE_DAILY whose goal was paused can stop counting only that goal. */
    suspend fun unlinkGoal(enrollmentId: String): Boolean = db.withTransaction {
        val e = dao.getEnrollment(enrollmentId) ?: return@withTransaction false
        val snapshot = decode(e.ruleSnapshot).copy(goalId = null)
        dao.updateEnrollment(e.copy(goalId = null, ruleSnapshot = encode(snapshot), updatedAtUtc = clock()))
        reevaluate(enrollmentId)
        true
    }

    /** Refreshes the day cache and lifecycle of every enrolment that can still change. */
    suspend fun reevaluateAll() {
        dao.allEnrollments().filter { it.lifecycle != EnrollmentLifecycle.QUIT }.forEach { reevaluate(it.id) }
    }

    private suspend fun reevaluate(id: String) {
        val e = dao.getEnrollment(id) ?: return
        val snapshot = decode(e.ruleSnapshot)
        val ledger = db.ledgerDao().observeConfirmed().first()
        val entries = db.savingDao().allEntries()
        val existing = dao.days(id)
        val evaluation = evaluate(
            snapshot,
            dao.pauses(id),
            existing.filter { it.attestedAtUtc != null },
            ledger.map { it.toLineFacts() },
            entries.map { AllocationFact(LocalDate.parse(it.effectiveLocal), it.goalId, if (it.kind == SavingEntryKind.ALLOCATE) it.amountVnd else -it.amountVnd, it.reversalOf != null) },
            today(),
            quit = e.lifecycle == EnrollmentLifecycle.QUIT,
        )
        val attestedAt = existing.associate { it.localDate to it.attestedAtUtc }
        val now = clock()
        dao.upsertDays(
            evaluation.days.map { d ->
                ChallengeDayEntity(id, d.date.toString(), d.state, d.measuredDong, attestedAt[d.date.toString()], now)
            },
        )
        dao.trimDays(id, evaluation.effectiveEnd.toString())
        if (e.lifecycle != evaluation.lifecycle || e.endLocal != evaluation.effectiveEnd.toString()) {
            dao.updateEnrollment(e.copy(lifecycle = evaluation.lifecycle, endLocal = evaluation.effectiveEnd.toString(), updatedAtUtc = now))
        }
    }

    private fun evaluate(
        snapshot: ChallengeSnapshot,
        pauses: List<ChallengePauseEntity>,
        attestedDays: List<ChallengeDayEntity>,
        ledger: List<LineFact>,
        allocations: List<AllocationFact>,
        today: LocalDate,
        quit: Boolean,
    ): Evaluation {
        val snapshotZone = ZoneId.of(snapshot.zoneId)
        // Only CONFIRMED expenses arrive here; income never offsets spending (spec §4).
        val expenses = ledger.filter { it.type == EntryType.EXPENSE }.map {
            ExpenseFact(Instant.ofEpochMilli(it.occurredAtUtc).atZone(snapshotZone).toLocalDate(), it.categoryId, it.amountDong)
        }
        return ChallengeEvaluator.evaluate(
            snapshot,
            pauses.map { PauseRange(LocalDate.parse(it.startLocal), it.endLocal?.let(LocalDate::parse)) },
            today,
            expenses,
            allocations,
            attestedDays.map { LocalDate.parse(it.localDate) }.toSet(),
            quit,
        )
    }

    private data class LineFact(val type: EntryType, val categoryId: String?, val amountDong: Long, val occurredAtUtc: Long)

    private fun com.vocamoney.data.local.entity.LedgerEntryEntity.toLineFacts() = LineFact(type, categoryId, amountVnd, occurredAtUtc)

    companion object {
        fun encode(s: ChallengeSnapshot): String = JSONObject().apply {
            put("templateCode", s.templateCode)
            put("templateVersion", s.templateVersion)
            put("durationDays", s.durationDays)
            s.dailyTargetDong?.let { put("dailyTargetDong", it) }
            s.capDong?.let { put("capDong", it) }
            put("categoryIds", JSONArray(s.categoryIds))
            put("excludedCategoryIds", JSONArray(s.excludedCategoryIds))
            put("zoneId", s.zoneId)
            put("start", s.start.toString())
            put("plannedEnd", s.plannedEnd.toString())
            s.goalId?.let { put("goalId", it) }
        }.toString()

        fun decode(json: String): ChallengeSnapshot {
            val o = JSONObject(json)
            fun list(key: String): List<String> = o.optJSONArray(key)?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
            return ChallengeSnapshot(
                templateCode = o.getString("templateCode"),
                templateVersion = o.getInt("templateVersion"),
                durationDays = o.getInt("durationDays"),
                dailyTargetDong = if (o.has("dailyTargetDong")) o.getLong("dailyTargetDong") else null,
                capDong = if (o.has("capDong")) o.getLong("capDong") else null,
                categoryIds = list("categoryIds"),
                excludedCategoryIds = list("excludedCategoryIds"),
                zoneId = o.getString("zoneId"),
                start = LocalDate.parse(o.getString("start")),
                plannedEnd = LocalDate.parse(o.getString("plannedEnd")),
                goalId = if (o.has("goalId")) o.getString("goalId") else null,
            )
        }
    }
}
