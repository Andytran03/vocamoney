package com.vocamoney.domain.bank

import org.junit.Assert.assertEquals
import org.junit.Test

class BankMatchingTest {
    private val now = 1_000_000_000_000L
    private val hour = 60L * 60 * 1000

    private fun c(id: String, amount: Long, agoHours: Long, direction: BankDirection = BankDirection.OUTFLOW) =
        BankCandidate(id, direction, amount, now - agoHours * hour)

    // BNK-06, TC-14: one fits → suggest it; two fit → the user chooses; none → no link is made up.
    @Test fun matchesExactAmountOnly() {
        assertEquals(MatchResult.One(c("a", 85_000, 1)), BankMatcher.match(85_000, now, listOf(c("a", 85_000, 1), c("b", 90_000, 1))))
        assertEquals(MatchResult.None, BankMatcher.match(80_000, now, listOf(c("a", 85_000, 1))))
        val two = BankMatcher.match(85_000, now, listOf(c("far", 85_000, 5), c("near", 85_000, 1)))
        assertEquals(listOf("near", "far"), (two as MatchResult.Choose).candidates.map { it.id })
    }

    @Test fun ignoresIncomeAndOldItems() {
        assertEquals(MatchResult.None, BankMatcher.match(85_000, now, listOf(c("in", 85_000, 1, BankDirection.INFLOW))))
        assertEquals(MatchResult.None, BankMatcher.match(85_000, now, listOf(c("old", 85_000, 49))))
    }

    // BR-05: allocations reconcile or show what is left; never more than the bank amount.
    @Test fun allocationReconciles() {
        assertEquals(AllocationCheck.Balanced, BankAllocation.check(120_000, listOf(30_000, 90_000)))
        assertEquals(AllocationCheck.Unallocated(20_000), BankAllocation.check(120_000, listOf(100_000)))
        assertEquals(AllocationCheck.Exceeds(10_000), BankAllocation.check(120_000, listOf(30_000, 100_000)))
        assertEquals(AllocationCheck.Invalid, BankAllocation.check(120_000, listOf(0)))
        // One spoken item takes the bank amount; the bank amount is never changed (BR-03).
        assertEquals(listOf(85_000L), BankAllocation.fit(85_000, listOf(90_000)))
    }
}
