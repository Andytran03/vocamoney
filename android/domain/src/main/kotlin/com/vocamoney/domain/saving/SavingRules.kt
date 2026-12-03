package com.vocamoney.domain.saving

import java.time.LocalDate

/**
 * Checks for one allocation, release or reversal against the goal as it is now (SAV-03).
 * The repository runs these inside the write transaction, so two releases can never both pass.
 */
object SavingRules {

    fun checkMove(
        kind: SavingEntryKind,
        amountDong: Long,
        effective: LocalDate,
        today: LocalDate,
        lifecycle: GoalLifecycle,
        netDong: Long,
    ): SavingRejection? = when {
        amountDong !in 1..com.vocamoney.domain.model.AmountVnd.MAX_DONG -> SavingRejection.AMOUNT_INVALID
        effective.isAfter(today) -> SavingRejection.DATE_IN_FUTURE
        lifecycle == GoalLifecycle.ARCHIVED -> SavingRejection.GOAL_ARCHIVED
        // A paused goal still lets money go back out.
        kind == SavingEntryKind.ALLOCATE && lifecycle == GoalLifecycle.PAUSED -> SavingRejection.GOAL_PAUSED
        kind == SavingEntryKind.RELEASE && amountDong > netDong -> SavingRejection.EXCEEDS_NET
        else -> null
    }

    /** A reversal is the opposite kind for the same amount, on the original date. */
    fun reversalKind(original: SavingEntryKind): SavingEntryKind =
        if (original == SavingEntryKind.ALLOCATE) SavingEntryKind.RELEASE else SavingEntryKind.ALLOCATE

    fun checkReversal(
        original: SavingEntryLine?,
        alreadyReversed: Boolean,
        lifecycle: GoalLifecycle,
        netDong: Long,
    ): SavingRejection? = when {
        original == null -> SavingRejection.ENTRY_NOT_FOUND
        original.reversalOf != null -> SavingRejection.NOT_REVERSIBLE
        alreadyReversed -> SavingRejection.ALREADY_REVERSED
        lifecycle == GoalLifecycle.ARCHIVED -> SavingRejection.GOAL_ARCHIVED
        reversalKind(original.kind) == SavingEntryKind.ALLOCATE && lifecycle == GoalLifecycle.PAUSED -> SavingRejection.GOAL_PAUSED
        reversalKind(original.kind) == SavingEntryKind.RELEASE && original.amountDong > netDong -> SavingRejection.EXCEEDS_NET
        else -> null
    }

    fun checkArchive(netDong: Long): SavingRejection? = if (netDong != 0L) SavingRejection.ARCHIVE_NEEDS_ZERO_NET else null

    fun checkDelete(entryCount: Int): SavingRejection? = if (entryCount > 0) SavingRejection.DELETE_HAS_ENTRIES else null
}
