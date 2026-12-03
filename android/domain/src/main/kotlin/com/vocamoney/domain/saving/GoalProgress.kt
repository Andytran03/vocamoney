package com.vocamoney.domain.saving

import java.time.LocalDate

/** Net, remaining and the derived states of one goal (SAV-04). */
data class GoalProgress(
    val netDong: Long,
    val targetDong: Long,
    val remainingDong: Long,
    /** Real percentage, may exceed 100. The bar caps it, the text does not. */
    val percent: Int,
    val reached: Boolean,
    val overdue: Boolean,
) {
    /** Fraction for a progress bar, 0..1. */
    val barFraction: Float get() = if (targetDong <= 0) 0f else (netDong.toDouble() / targetDong).coerceIn(0.0, 1.0).toFloat()

    companion object {
        /** net = Σ ALLOCATE − Σ RELEASE; reversal entries count with their own kind. */
        fun net(entries: List<SavingEntryLine>): Long = entries.fold(0L) { acc, e ->
            when (e.kind) {
                SavingEntryKind.ALLOCATE -> Math.addExact(acc, e.amountDong)
                SavingEntryKind.RELEASE -> Math.subtractExact(acc, e.amountDong)
            }
        }

        fun of(goal: SavingGoal, netDong: Long, today: LocalDate): GoalProgress {
            val remaining = (goal.targetDong - netDong).coerceAtLeast(0)
            val reached = netDong >= goal.targetDong
            val percent = if (goal.targetDong <= 0) 0 else (netDong.coerceAtLeast(0).toBigInteger() * 100.toBigInteger() / goal.targetDong.toBigInteger()).toInt()
            return GoalProgress(
                netDong = netDong,
                targetDong = goal.targetDong,
                remainingDong = remaining,
                percent = percent,
                reached = reached,
                overdue = !reached && goal.deadline != null && goal.deadline.isBefore(today),
            )
        }
    }
}
