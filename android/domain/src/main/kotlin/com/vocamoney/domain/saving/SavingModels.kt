package com.vocamoney.domain.saving

import com.vocamoney.domain.model.AmountVnd
import com.vocamoney.domain.model.EntrySource
import java.time.LocalDate

/*
 * Tích lũy (saving goals), slice S1 of the Saving & Challenge spec v2.1.
 * A goal's money is a record of earmarked money that the user keeps themselves: nothing is
 * moved and nothing is written to the ledger (SAV-06).
 */

enum class GoalPriority { HIGH, NORMAL, LOW }

/** Reached and overdue are derived on read, never stored (SAV-04). */
enum class GoalLifecycle { ACTIVE, PAUSED, ARCHIVED }

enum class SavingEntryKind { ALLOCATE, RELEASE }

/** One append-only allocation or release. A correction is a reversal entry, never a delete (SAV-03). */
data class SavingEntryLine(
    val id: String,
    val goalId: String,
    val kind: SavingEntryKind,
    val amountDong: Long,
    val effectiveLocal: LocalDate,
    val note: String?,
    val source: EntrySource,
    /** Set on a reversal: the entry it cancels. */
    val reversalOf: String?,
    val createdAtUtc: Long,
)

data class SavingGoal(
    val id: String,
    val name: String,
    val targetDong: Long,
    val deadline: LocalDate?,
    val priority: GoalPriority,
    val iconKey: String,
    val lifecycle: GoalLifecycle,
    val createdAtUtc: Long,
)

/** What the create/edit form asks for. Validate with [GoalRules.validate] before writing. */
data class GoalDraft(
    val name: String,
    val targetText: String,
    val deadline: LocalDate?,
    val priority: GoalPriority = GoalPriority.NORMAL,
    val iconKey: String = GoalRules.DEFAULT_ICON,
)

enum class GoalError { NAME_BLANK, NAME_TOO_LONG, TARGET_INVALID, DEADLINE_PAST }

/** A validated goal, ready to write. */
data class ValidGoal(
    val name: String,
    val target: AmountVnd,
    val deadline: LocalDate?,
    val priority: GoalPriority,
    val iconKey: String,
)

/** Why an allocation, release or reversal was refused. Nothing is written in each case. */
enum class SavingRejection {
    GOAL_NOT_FOUND,
    GOAL_PAUSED,
    GOAL_ARCHIVED,
    AMOUNT_INVALID,
    DATE_IN_FUTURE,
    EXCEEDS_NET,
    ENTRY_NOT_FOUND,
    ALREADY_REVERSED,
    NOT_REVERSIBLE,
    ARCHIVE_NEEDS_ZERO_NET,
    DELETE_HAS_ENTRIES,
}
