package com.vocamoney.domain.challenge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ChallengeEvaluatorTest {
    private val start = LocalDate.of(2026, 12, 1)
    private val zone = "Asia/Ho_Chi_Minh"

    private fun saveDaily(goalId: String? = null) =
        ChallengeEvaluator.snapshotFor(ChallengeTemplate.SAVE_DAILY, start, zone, dailyTargetDong = 30_000, goalId = goalId)

    private fun noSpend() = ChallengeEvaluator.snapshotFor(
        ChallengeTemplate.NO_SPEND, start, zone, excludedCategoryIds = ChallengeTemplate.DEFAULT_NO_SPEND_EXCLUSIONS,
    )

    private fun cap(cap: Long = 100_000) =
        ChallengeEvaluator.snapshotFor(ChallengeTemplate.CATEGORY_CAP, start, zone, capDong = cap, categoryIds = listOf("FOOD_COFFEE"))

    private fun day(n: Long) = start.plusDays(n)

    @Test fun snapshotDates() {
        assertEquals(LocalDate.of(2026, 12, 30), saveDaily().plannedEnd)
        assertEquals(LocalDate.of(2026, 12, 7), noSpend().plannedEnd)
        assertEquals(LocalDate.of(2026, 12, 14), cap().plannedEnd)
    }

    // AC10: an allocation then its reversal on the same original date.
    @Test fun saveDailyCountsNetAllocationPerDay() {
        val allocations = listOf(
            AllocationFact(day(0), "g", 30_000, false),
            AllocationFact(day(1), "g", 30_000, false),
            AllocationFact(day(1), "g", -30_000, true),
            AllocationFact(day(2), "other", 50_000, false),
        )
        val e = ChallengeEvaluator.evaluate(saveDaily(), emptyList(), day(3), emptyList(), allocations, emptySet())
        assertEquals(listOf(DayState.MET, DayState.NOT_MET, DayState.MET, DayState.PENDING), e.days.take(4).map { it.state })
        assertEquals(1, e.currentStreak)
        assertEquals(1, e.bestStreak)
        val linked = ChallengeEvaluator.evaluate(saveDaily("g"), emptyList(), day(3), emptyList(), allocations, emptySet())
        assertEquals(DayState.NOT_MET, linked.days[2].state)
        assertEquals(EnrollmentLifecycle.ACTIVE, e.lifecycle)
    }

    // AC11 + AC12 + AC27.
    @Test fun noSpendNeedsAttestationAndHonoursExclusions() {
        val expenses = listOf(
            ExpenseFact(day(1), "FOOD_GROCERIES", 200_000),
            ExpenseFact(day(2), "FOOD_COFFEE", 35_000),
            ExpenseFact(day(3), null, 10_000),
        )
        val e = ChallengeEvaluator.evaluate(noSpend(), emptyList(), day(4), expenses, emptyList(), setOf(day(1)))
        assertEquals(
            listOf(DayState.UNVERIFIED, DayState.MET, DayState.NOT_MET, DayState.NOT_MET, DayState.PENDING),
            e.days.take(5).map { it.state },
        )
        assertEquals(0, e.currentStreak)
        assertEquals(1, e.bestStreak)
    }

    @Test fun noSpendEndsUnverifiedWithoutAttestation() {
        val after = day(8)
        val e = ChallengeEvaluator.evaluate(noSpend(), emptyList(), after, emptyList(), emptyList(), (0L..5L).map(::day).toSet())
        assertEquals(EnrollmentLifecycle.UNVERIFIED, e.lifecycle)
        assertTrue(!e.canAttest)
        val all = ChallengeEvaluator.evaluate(noSpend(), emptyList(), day(7), emptyList(), emptyList(), (0L..6L).map(::day).toSet())
        assertEquals(EnrollmentLifecycle.COMPLETED, all.lifecycle)
        assertTrue(all.canAttest)
        assertEquals(7, all.bestStreak)
    }

    // AC14: exactly at the cap is within; one đồng more is over; final only after close and confirmation.
    @Test fun capIsJudgedOnTheWholeWindow() {
        val exact = listOf(ExpenseFact(day(0), "FOOD_COFFEE", 60_000), ExpenseFact(day(2), "FOOD_COFFEE", 40_000))
        val mid = ChallengeEvaluator.evaluate(cap(), emptyList(), day(3), exact, emptyList(), emptySet())
        assertEquals(100_000L, mid.capSpentDong)
        assertEquals(CapRisk.NEAR, mid.capRisk)
        assertEquals(EnrollmentLifecycle.ACTIVE, mid.lifecycle)
        val over = ChallengeEvaluator.evaluate(cap(), emptyList(), day(3), exact + ExpenseFact(day(2), "FOOD_COFFEE", 1), emptyList(), emptySet())
        assertEquals(CapRisk.OVER, over.capRisk)
        assertEquals(EnrollmentLifecycle.ACTIVE, over.lifecycle)
        val closed = ChallengeEvaluator.evaluate(cap(), emptyList(), day(14), exact, emptyList(), emptySet())
        assertEquals(EnrollmentLifecycle.UNVERIFIED, closed.lifecycle)
        val confirmed = ChallengeEvaluator.evaluate(cap(), emptyList(), day(14), exact, emptyList(), setOf(day(13)))
        assertEquals(EnrollmentLifecycle.COMPLETED, confirmed.lifecycle)
        val failed = ChallengeEvaluator.evaluate(cap(), emptyList(), day(14), exact + ExpenseFact(day(5), "FOOD_COFFEE", 1), emptyList(), setOf(day(13)))
        assertEquals(EnrollmentLifecycle.NOT_MET, failed.lifecycle)
        assertEquals(0, failed.bestStreak)
    }

    @Test fun uncategorisedIsAWarningForCap() {
        val e = ChallengeEvaluator.evaluate(cap(), emptyList(), day(3), listOf(ExpenseFact(day(1), null, 50_000), ExpenseFact(day(1), "UNCATEGORIZED", 5)), emptyList(), emptySet())
        assertEquals(0L, e.capSpentDong)
        assertEquals(2, e.uncategorizedCount)
    }

    // AC18: paused days extend the end date; a streak skips them.
    @Test fun pausesExtendTheWindow() {
        val pauses = listOf(PauseRange(day(2), day(3)))
        val e = ChallengeEvaluator.evaluate(noSpend(), pauses, day(10), emptyList(), emptyList(), (0L..10L).map(::day).toSet())
        assertEquals(day(8), e.effectiveEnd)
        assertEquals(listOf(DayState.MET, DayState.MET, DayState.PAUSED, DayState.PAUSED, DayState.MET), e.days.take(5).map { it.state })
        assertEquals(7, e.bestStreak)
        assertEquals(EnrollmentLifecycle.COMPLETED, e.lifecycle)
        val open = ChallengeEvaluator.evaluate(noSpend(), listOf(PauseRange(day(2), null)), day(4), emptyList(), emptyList(), emptySet())
        assertEquals(EnrollmentLifecycle.PAUSED, open.lifecycle)
        assertEquals(day(9), open.effectiveEnd)
    }

    @Test fun quitKeepsHistory() {
        val e = ChallengeEvaluator.evaluate(saveDaily(), emptyList(), day(3), emptyList(), emptyList(), emptySet(), quit = true)
        assertEquals(EnrollmentLifecycle.QUIT, e.lifecycle)
        assertEquals(30, e.days.size)
    }

    // AC19: the same data always gives the same result, so a rebuild is safe.
    @Test fun deterministic() {
        val a = ChallengeEvaluator.evaluate(saveDaily(), emptyList(), day(5), emptyList(), listOf(AllocationFact(day(0), "g", 40_000, false)), emptySet())
        val b = ChallengeEvaluator.evaluate(saveDaily(), emptyList(), day(5), emptyList(), listOf(AllocationFact(day(0), "g", 40_000, false)), emptySet())
        assertEquals(a, b)
    }
}
