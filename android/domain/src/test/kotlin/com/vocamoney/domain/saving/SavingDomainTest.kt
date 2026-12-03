package com.vocamoney.domain.saving

import com.vocamoney.domain.model.EntrySource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SavingDomainTest {
    private val today = LocalDate.of(2026, 12, 3)

    private fun goal(target: Long, deadline: LocalDate? = null) =
        SavingGoal("g", "Du lịch", target, deadline, GoalPriority.NORMAL, "WALLET", GoalLifecycle.ACTIVE, 0)

    private fun entry(id: String, kind: SavingEntryKind, amount: Long, reversalOf: String? = null) =
        SavingEntryLine(id, "g", kind, amount, today, null, EntrySource.MANUAL, reversalOf, 0)

    // AC02: invalid inputs are rejected.
    @Test fun goalValidation() {
        assertEquals(setOf(GoalError.NAME_BLANK), GoalRules.errors(GoalDraft("  ", "1tr", null), today))
        assertEquals(setOf(GoalError.TARGET_INVALID), GoalRules.errors(GoalDraft("Quỹ", "0", null), today))
        assertEquals(setOf(GoalError.TARGET_INVALID), GoalRules.errors(GoalDraft("Quỹ", "-5000", null), today))
        assertEquals(setOf(GoalError.TARGET_INVALID), GoalRules.errors(GoalDraft("Quỹ", "101 tỷ", null), today))
        assertEquals(setOf(GoalError.TARGET_INVALID), GoalRules.errors(GoalDraft("Quỹ", "", null), today))
        assertEquals(setOf(GoalError.NAME_TOO_LONG), GoalRules.errors(GoalDraft("x".repeat(41), "1tr", null), today))
        assertEquals(setOf(GoalError.DEADLINE_PAST), GoalRules.errors(GoalDraft("Quỹ", "1tr", today.minusDays(1)), today))
        val ok = GoalRules.validate(GoalDraft("  Đi Nhật ", "20 triệu", today), today)!!
        assertEquals("Đi Nhật", ok.name)
        assertEquals(20_000_000L, ok.target.dong)
        assertEquals(100_000_000_000L, GoalRules.parseTarget("100 tỷ")!!.dong)
        assertEquals(20_000_000L, GoalRules.parseTarget("20.000.000")!!.dong)
    }

    @Test fun editKeepsAnUnchangedPastDeadline() {
        val past = today.minusDays(10)
        assertTrue(GoalRules.validateEdit(GoalDraft("Quỹ", "1tr", past), past, today) != null)
        assertNull(GoalRules.validateEdit(GoalDraft("Quỹ", "1tr", past.minusDays(1)), past, today))
    }

    @Test fun duplicateNameIsOnlyAHint() {
        val others = listOf(goal(1_000_000))
        assertTrue(GoalRules.isDuplicateName(" du lịch", others))
        assertFalse(GoalRules.isDuplicateName("Du lịch", others, exceptId = "g"))
    }

    // AC03: target 1tr, allocate 100k, release 40k.
    @Test fun netAndPercent() {
        val entries = listOf(entry("a", SavingEntryKind.ALLOCATE, 100_000), entry("b", SavingEntryKind.RELEASE, 40_000))
        val p = GoalProgress.of(goal(1_000_000), GoalProgress.net(entries), today)
        assertEquals(60_000L, p.netDong)
        assertEquals(6, p.percent)
        assertEquals(940_000L, p.remainingDong)
        assertFalse(p.reached)
    }

    // AC08: reached is derived, and goes away when the target rises.
    @Test fun reachedIsDerivedAndShowsAbove100() {
        assertTrue(GoalProgress.of(goal(100_000), 150_000, today).reached)
        assertEquals(150, GoalProgress.of(goal(100_000), 150_000, today).percent)
        assertEquals(1f, GoalProgress.of(goal(100_000), 150_000, today).barFraction)
        assertFalse(GoalProgress.of(goal(200_000), 150_000, today).reached)
    }

    @Test fun overdueOnlyWhenNotReached() {
        assertTrue(GoalProgress.of(goal(100_000, today.minusDays(1)), 0, today).overdue)
        assertFalse(GoalProgress.of(goal(100_000, today.minusDays(1)), 100_000, today).overdue)
        assertFalse(GoalProgress.of(goal(100_000, today), 0, today).overdue)
    }

    // AC09: today, tomorrow, 3 days, past, none, 29/02.
    @Test fun plannerCases() {
        assertEquals(SavingPlan.Rates(1, 900_000, 900_000, 900_000), SavingPlanner.plan(900_000, today, today))
        assertEquals(SavingPlan.Rates(2, 450_000, 900_000, 900_000), SavingPlanner.plan(900_000, today.plusDays(1), today))
        // 3 days: weekly and monthly are capped by what is left (v2.0 showed 9.000.000).
        assertEquals(SavingPlan.Rates(3, 300_000, 900_000, 900_000), SavingPlanner.plan(900_000, today.plusDays(2), today))
        assertEquals(SavingPlan.PastDeadline, SavingPlanner.plan(900_000, today.minusDays(1), today))
        assertEquals(SavingPlan.NoDeadline, SavingPlanner.plan(900_000, null, today))
        assertEquals(SavingPlan.Reached, SavingPlanner.plan(0, today, today))
        val leap = SavingPlanner.plan(1_000_000, LocalDate.of(2028, 2, 29), LocalDate.of(2028, 2, 1)) as SavingPlan.Rates
        assertEquals(29L, leap.days)
        assertEquals(34_483L, leap.dailyDong)
        assertEquals(241_380L, leap.weeklyDong)
        assertEquals(1_000_000L, leap.monthlyDong)
        val long = SavingPlanner.plan(20_000_000, today.plusDays(179), today) as SavingPlan.Rates
        assertEquals(180L, long.days)
        assertEquals(111_112L, long.dailyDong)
        assertEquals(777_778L, long.weeklyDong)
        assertEquals(3_333_334L, long.monthlyDong)
    }

    @Test fun plannerHandlesLargestTarget() {
        val r = SavingPlanner.plan(100_000_000_000L, today.plusDays(9), today) as SavingPlan.Rates
        assertEquals(10_000_000_000L, r.dailyDong)
        assertEquals(70_000_000_000L, r.weeklyDong)
        assertEquals(100_000_000_000L, r.monthlyDong)
    }

    // AC07 and SAV-03.
    @Test fun moveRules() {
        assertNull(SavingRules.checkMove(SavingEntryKind.ALLOCATE, 1, today, today, GoalLifecycle.ACTIVE, 0))
        assertEquals(SavingRejection.EXCEEDS_NET, SavingRules.checkMove(SavingEntryKind.RELEASE, 501, today, today, GoalLifecycle.ACTIVE, 500))
        assertNull(SavingRules.checkMove(SavingEntryKind.RELEASE, 500, today, today, GoalLifecycle.PAUSED, 500))
        assertEquals(SavingRejection.GOAL_PAUSED, SavingRules.checkMove(SavingEntryKind.ALLOCATE, 5, today, today, GoalLifecycle.PAUSED, 0))
        assertEquals(SavingRejection.GOAL_ARCHIVED, SavingRules.checkMove(SavingEntryKind.RELEASE, 5, today, today, GoalLifecycle.ARCHIVED, 10))
        assertEquals(SavingRejection.DATE_IN_FUTURE, SavingRules.checkMove(SavingEntryKind.ALLOCATE, 5, today.plusDays(1), today, GoalLifecycle.ACTIVE, 0))
        assertEquals(SavingRejection.AMOUNT_INVALID, SavingRules.checkMove(SavingEntryKind.ALLOCATE, 0, today, today, GoalLifecycle.ACTIVE, 0))
        assertEquals(SavingRejection.ARCHIVE_NEEDS_ZERO_NET, SavingRules.checkArchive(1))
        assertNull(SavingRules.checkArchive(0))
        assertEquals(SavingRejection.DELETE_HAS_ENTRIES, SavingRules.checkDelete(1))
    }

    @Test fun reversalRules() {
        val alloc = entry("a", SavingEntryKind.ALLOCATE, 300_000)
        assertNull(SavingRules.checkReversal(alloc, false, GoalLifecycle.ACTIVE, 300_000))
        assertEquals(SavingRejection.EXCEEDS_NET, SavingRules.checkReversal(alloc, false, GoalLifecycle.ACTIVE, 100_000))
        assertEquals(SavingRejection.ALREADY_REVERSED, SavingRules.checkReversal(alloc, true, GoalLifecycle.ACTIVE, 300_000))
        assertEquals(SavingRejection.NOT_REVERSIBLE, SavingRules.checkReversal(entry("r", SavingEntryKind.RELEASE, 1, "a"), false, GoalLifecycle.ACTIVE, 0))
        assertEquals(SavingRejection.ENTRY_NOT_FOUND, SavingRules.checkReversal(null, false, GoalLifecycle.ACTIVE, 0))
        val release = entry("b", SavingEntryKind.RELEASE, 40_000)
        assertEquals(SavingRejection.GOAL_PAUSED, SavingRules.checkReversal(release, false, GoalLifecycle.PAUSED, 0))
        assertEquals(SavingEntryKind.ALLOCATE, SavingRules.reversalKind(SavingEntryKind.RELEASE))
    }
}
