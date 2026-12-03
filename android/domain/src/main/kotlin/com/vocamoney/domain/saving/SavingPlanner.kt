package com.vocamoney.domain.saving

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** What the goal screen suggests putting aside. Never a promise that the goal is feasible. */
sealed interface SavingPlan {
    data object NoDeadline : SavingPlan
    data object Reached : SavingPlan

    /** The deadline has passed: "Xem lại kế hoạch", no rate. */
    data object PastDeadline : SavingPlan

    /** [monthlyDong] is shown as "khoảng" (30-day month). Weekly and monthly never exceed what is left. */
    data class Rates(val days: Long, val dailyDong: Long, val weeklyDong: Long, val monthlyDong: Long) : SavingPlan
}

/** SAV-05. Integer arithmetic on non-negative Long, with overflow checks. */
object SavingPlanner {
    fun plan(remainingDong: Long, deadline: LocalDate?, today: LocalDate): SavingPlan {
        require(remainingDong >= 0) { "remaining must not be negative" }
        if (remainingDong == 0L) return SavingPlan.Reached
        if (deadline == null) return SavingPlan.NoDeadline
        if (deadline.isBefore(today)) return SavingPlan.PastDeadline
        // Inclusive: a deadline today leaves one day.
        val days = ChronoUnit.DAYS.between(today, deadline) + 1
        return SavingPlan.Rates(
            days = days,
            dailyDong = ceilDiv(remainingDong, days),
            weeklyDong = minOf(remainingDong, ceilDiv(Math.multiplyExact(remainingDong, 7L), days)),
            monthlyDong = minOf(remainingDong, ceilDiv(Math.multiplyExact(remainingDong, 30L), days)),
        )
    }

    private fun ceilDiv(a: Long, b: Long): Long = (a + b - 1) / b
}
