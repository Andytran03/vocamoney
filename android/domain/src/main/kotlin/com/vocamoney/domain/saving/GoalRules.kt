package com.vocamoney.domain.saving

import com.vocamoney.domain.model.AmountVnd
import com.vocamoney.domain.parser.AmountExtractor
import java.time.LocalDate

/** Validation for goals and allocations (SAV-01, SAV-03). Pure and deterministic. */
object GoalRules {
    const val MAX_NAME_CHARS = 40
    const val MAX_NOTE_CHARS = 80
    const val DEFAULT_ICON = "WALLET"

    /** Icons the form offers; stored by name so the set can grow without a migration. */
    val ICON_KEYS = listOf("WALLET", "SPARKLE", "TRANSPORT", "EDUCATION", "PHONE", "SHOPPING", "HOME", "CART")

    fun errors(draft: GoalDraft, today: LocalDate): Set<GoalError> {
        val name = draft.name.trim()
        val errors = mutableSetOf<GoalError>()
        if (name.isEmpty()) errors += GoalError.NAME_BLANK
        if (name.length > MAX_NAME_CHARS) errors += GoalError.NAME_TOO_LONG
        if (parseTarget(draft.targetText) == null) errors += GoalError.TARGET_INVALID
        if (draft.deadline != null && draft.deadline.isBefore(today)) errors += GoalError.DEADLINE_PAST
        return errors
    }

    /** The goal to write, or null while any rule fails. */
    fun validate(draft: GoalDraft, today: LocalDate): ValidGoal? {
        if (errors(draft, today).isNotEmpty()) return null
        return ValidGoal(
            name = draft.name.trim(),
            target = parseTarget(draft.targetText)!!,
            deadline = draft.deadline,
            priority = draft.priority,
            iconKey = draft.iconKey.takeIf { it in ICON_KEYS } ?: DEFAULT_ICON,
        )
    }

    /**
     * When editing, a deadline that has already passed may stay as it is; only a new or changed
     * deadline must be today or later.
     */
    fun validateEdit(draft: GoalDraft, previousDeadline: LocalDate?, today: LocalDate): ValidGoal? {
        val unchangedPast = draft.deadline != null && draft.deadline == previousDeadline
        val checked = if (unchangedPast) draft.copy(deadline = null) else draft
        return validate(checked, today)?.copy(deadline = draft.deadline)
    }

    /** "20 triệu", "20tr", "20000000" or "20.000.000": 1 đồng to 100 tỷ, whole đồng only (AC02). */
    fun parseTarget(text: String): AmountVnd? = AmountExtractor.parseField(text)?.let(AmountVnd::of)

    /** Same rules as the target; used by the allocation sheet. */
    fun parseAmount(text: String): AmountVnd? = parseTarget(text)

    /** Duplicate names are allowed (goals are identified by ID); the form only hints (SAV-01). */
    fun isDuplicateName(name: String, others: List<SavingGoal>, exceptId: String? = null): Boolean {
        val key = name.trim().lowercase()
        return key.isNotEmpty() && others.any { it.id != exceptId && it.lifecycle != GoalLifecycle.ARCHIVED && it.name.trim().lowercase() == key }
    }

    fun cleanNote(note: String?): String? = note?.trim()?.take(MAX_NOTE_CHARS)?.ifEmpty { null }
}
