package com.vocamoney.domain.bank

import kotlin.math.abs

/** What the matcher needs to know about a transaction waiting in the inbox. */
data class BankCandidate(
    val id: String,
    val direction: BankDirection,
    val amountDong: Long?,
    /** occurred_at, or when the notification arrived if the bank gave no time. */
    val atUtc: Long,
)

sealed interface MatchResult {
    data object None : MatchResult
    data class One(val candidate: BankCandidate) : MatchResult

    /** Two or more fit: the user must choose (BR-07, TC-14). Closest first. */
    data class Choose(val candidates: List<BankCandidate>) : MatchResult
}

object BankMatcher {
    /** A spoken "vừa chuyển khoản" looks back this far. */
    const val WINDOW_MILLIS: Long = 48L * 60 * 60 * 1000

    /**
     * Pending outflows with exactly [amountDong] within the window of [nowUtc]. A different
     * amount is never a match: the bank amount is not corrected to fit (BR-03).
     */
    fun match(amountDong: Long?, nowUtc: Long, pending: List<BankCandidate>): MatchResult {
        val fits = pending
            .filter { it.direction != BankDirection.INFLOW }
            .filter { amountDong == null || it.amountDong == amountDong }
            .filter { it.atUtc in (nowUtc - WINDOW_MILLIS)..(nowUtc + 5 * 60 * 1000) }
            .sortedBy { abs(nowUtc - it.atUtc) }
        return when (fits.size) {
            0 -> MatchResult.None
            1 -> MatchResult.One(fits.single())
            else -> MatchResult.Choose(fits)
        }
    }
}

sealed interface AllocationCheck {
    data object Balanced : AllocationCheck

    /** Items add up to less than the bank amount; the rest stays visibly unallocated (BR-05). */
    data class Unallocated(val remainingDong: Long) : AllocationCheck

    /** Items add up to more than the bank amount. Refused: it would inflate spending. */
    data class Exceeds(val overDong: Long) : AllocationCheck

    data object Invalid : AllocationCheck
}

object BankAllocation {
    fun check(bankAmountDong: Long, itemAmounts: List<Long>): AllocationCheck {
        if (itemAmounts.isEmpty() || itemAmounts.any { it <= 0 }) return AllocationCheck.Invalid
        val sum = itemAmounts.fold(0L) { acc, a -> Math.addExact(acc, a) }
        return when {
            sum == bankAmountDong -> AllocationCheck.Balanced
            sum < bankAmountDong -> AllocationCheck.Unallocated(bankAmountDong - sum)
            else -> AllocationCheck.Exceeds(sum - bankAmountDong)
        }
    }

    /**
     * Fits spoken amounts to a bank amount: one item always takes the bank amount (the spoken
     * one is shown as a conflict when it differs); several items keep what was said.
     */
    fun fit(bankAmountDong: Long, spoken: List<Long>): List<Long> =
        if (spoken.size <= 1) listOf(bankAmountDong) else spoken
}
