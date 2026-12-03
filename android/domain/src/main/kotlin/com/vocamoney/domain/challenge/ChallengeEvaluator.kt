package com.vocamoney.domain.challenge

import java.time.LocalDate

/**
 * Pure, deterministic evaluation of one enrolment from authoritative data (spec §4 "Recompute"):
 * the same inputs always give the same days and states, so the day cache can be rebuilt at any time.
 */
object ChallengeEvaluator {
    private const val UNCATEGORIZED = "UNCATEGORIZED"

    fun evaluate(
        snapshot: ChallengeSnapshot,
        pauses: List<PauseRange>,
        today: LocalDate,
        expenses: List<ExpenseFact>,
        allocations: List<AllocationFact>,
        attested: Set<LocalDate>,
        quit: Boolean = false,
    ): Evaluation {
        val window = window(snapshot, pauses, today)
        val effectiveEnd = window.last().first
        val ruleType = snapshot.template?.ruleType ?: RuleType.DAILY_ALLOCATION
        val allClosed = effectiveEnd.isBefore(today)
        val canAttest = !today.isAfter(effectiveEnd.plusDays(1))

        // CATEGORY_CAP totals for the whole window (not by day): uncategorised entries are not counted.
        val inWindow = window.filter { !it.second }.map { it.first }.toSet()
        val capExpenses = expenses.filter { it.date in inWindow && it.categoryId != null && it.categoryId != UNCATEGORIZED && it.categoryId in snapshot.categoryIds }
        val capSpent = capExpenses.fold(0L) { acc, e -> Math.addExact(acc, e.amountDong) }
        val uncategorized = expenses.count { it.date in inWindow && (it.categoryId == null || it.categoryId == UNCATEGORIZED) }

        var runningCap = 0L
        val days = window.map { (date, paused) ->
            val closed = date.isBefore(today)
            val isAttested = date in attested
            if (paused) return@map DayResult(date, DayState.PAUSED, null, isAttested)
            when (ruleType) {
                RuleType.DAILY_ALLOCATION -> {
                    val measured = allocations
                        .filter { it.date == date && (snapshot.goalId == null || it.goalId == snapshot.goalId) }
                        .fold(0L) { acc, a -> Math.addExact(acc, a.signedDong) }
                    val state = when {
                        !closed -> DayState.PENDING
                        measured >= (snapshot.dailyTargetDong ?: Long.MAX_VALUE) -> DayState.MET
                        else -> DayState.NOT_MET
                    }
                    DayResult(date, state, measured, isAttested)
                }
                RuleType.NO_DISCRETIONARY_SPEND -> {
                    // Uncategorised spending counts as discretionary (AC27).
                    val spent = expenses.filter { it.date == date && (it.categoryId == null || it.categoryId !in snapshot.excludedCategoryIds) }
                        .fold(0L) { acc, e -> Math.addExact(acc, e.amountDong) }
                    val state = when {
                        spent > 0 -> if (closed) DayState.NOT_MET else DayState.PENDING
                        !closed -> DayState.PENDING
                        // No records is not proof of no spending: the user must say so (AC11).
                        isAttested -> DayState.MET
                        else -> DayState.UNVERIFIED
                    }
                    DayResult(date, state, spent, isAttested)
                }
                RuleType.CATEGORY_SPEND_LIMIT -> {
                    val spentToday = capExpenses.filter { it.date == date }.fold(0L) { acc, e -> Math.addExact(acc, e.amountDong) }
                    runningCap = Math.addExact(runningCap, spentToday)
                    val state = when {
                        !closed -> DayState.PENDING
                        runningCap <= (snapshot.capDong ?: Long.MAX_VALUE) -> DayState.MET
                        else -> DayState.NOT_MET
                    }
                    DayResult(date, state, spentToday, isAttested)
                }
            }
        }

        val coverageConfirmed = effectiveEnd in attested
        val counted = days.filter { it.state != DayState.PAUSED }
        val lifecycle = when {
            quit -> EnrollmentLifecycle.QUIT
            !allClosed -> if (pauses.any { it.end == null }) EnrollmentLifecycle.PAUSED else EnrollmentLifecycle.ACTIVE
            ruleType == RuleType.CATEGORY_SPEND_LIMIT -> when {
                capSpent > (snapshot.capDong ?: Long.MAX_VALUE) -> EnrollmentLifecycle.NOT_MET
                coverageConfirmed -> EnrollmentLifecycle.COMPLETED
                else -> EnrollmentLifecycle.UNVERIFIED
            }
            counted.any { it.state == DayState.NOT_MET } -> EnrollmentLifecycle.NOT_MET
            counted.any { it.state == DayState.UNVERIFIED } -> EnrollmentLifecycle.UNVERIFIED
            else -> EnrollmentLifecycle.COMPLETED
        }

        val (current, best) = if (ruleType == RuleType.CATEGORY_SPEND_LIMIT) 0 to 0 else streaks(days, today)
        val cap = snapshot.capDong
        val risk = when {
            ruleType != RuleType.CATEGORY_SPEND_LIMIT || cap == null -> CapRisk.NONE
            capSpent > cap -> CapRisk.OVER
            capSpent * 5 >= cap * 4 -> CapRisk.NEAR
            else -> CapRisk.NONE
        }
        return Evaluation(
            days = days,
            effectiveEnd = effectiveEnd,
            lifecycle = lifecycle,
            currentStreak = current,
            bestStreak = best,
            metDays = days.count { it.state == DayState.MET },
            capSpentDong = capSpent,
            capRisk = risk,
            uncategorizedCount = uncategorized,
            canAttest = canAttest,
            coverageConfirmed = coverageConfirmed,
        )
    }

    /**
     * Days from the start, each marked paused or not, until [ChallengeSnapshot.durationDays]
     * unpaused days are counted: every paused day pushes the end back by one (AC18).
     * An open pause covers days up to today only; later days are planned as unpaused.
     */
    fun window(snapshot: ChallengeSnapshot, pauses: List<PauseRange>, today: LocalDate): List<Pair<LocalDate, Boolean>> {
        val result = mutableListOf<Pair<LocalDate, Boolean>>()
        var date = snapshot.start
        var counted = 0
        val limit = snapshot.durationDays + 3_660 // guard against an endless loop
        while (counted < snapshot.durationDays && result.size < limit) {
            val paused = pauses.any { p ->
                !date.isBefore(p.start) && (p.end?.let { !date.isAfter(it) } ?: !date.isAfter(today))
            }
            result += date to paused
            if (!paused) counted++
            date = date.plusDays(1)
        }
        return result
    }

    /** Consecutive closed MET days, skipping paused ones; UNVERIFIED and NOT_MET break the run. */
    private fun streaks(days: List<DayResult>, today: LocalDate): Pair<Int, Int> {
        var run = 0
        var best = 0
        days.filter { it.date.isBefore(today) && it.state != DayState.PAUSED }.forEach { d ->
            run = if (d.state == DayState.MET) run + 1 else 0
            best = maxOf(best, run)
        }
        return run to best
    }

    /** Snapshot for a new enrolment starting [today] (default start = today, spec §4). */
    fun snapshotFor(
        template: ChallengeTemplate,
        today: LocalDate,
        zoneId: String,
        dailyTargetDong: Long? = null,
        capDong: Long? = null,
        categoryIds: List<String> = emptyList(),
        excludedCategoryIds: List<String> = emptyList(),
        goalId: String? = null,
    ) = ChallengeSnapshot(
        templateCode = template.code,
        templateVersion = template.version,
        durationDays = template.durationDays,
        dailyTargetDong = dailyTargetDong,
        capDong = capDong,
        categoryIds = categoryIds,
        excludedCategoryIds = excludedCategoryIds,
        zoneId = zoneId,
        start = today,
        plannedEnd = today.plusDays(template.durationDays - 1L),
        goalId = goalId,
    )
}
