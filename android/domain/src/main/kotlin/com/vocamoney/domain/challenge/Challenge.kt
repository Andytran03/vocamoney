package com.vocamoney.domain.challenge

import java.time.LocalDate

/*
 * Thử thách (slice S3, Saving & Challenge spec v2.1 §4). A challenge never creates or moves
 * money; it only reads confirmed ledger entries, saving allocations and the user's attestations.
 */

enum class RuleType { DAILY_ALLOCATION, NO_DISCRETIONARY_SPEND, CATEGORY_SPEND_LIMIT }

/** Versioned template definitions (not a table). Defaults are editable suggestions. */
enum class ChallengeTemplate(
    val code: String,
    val version: Int,
    val ruleType: RuleType,
    val durationDays: Int,
) {
    SAVE_DAILY("SAVE_DAILY", 1, RuleType.DAILY_ALLOCATION, 30),
    NO_SPEND("NO_SPEND", 1, RuleType.NO_DISCRETIONARY_SPEND, 7),
    CATEGORY_CAP("CATEGORY_CAP", 1, RuleType.CATEGORY_SPEND_LIMIT, 14),
    ;

    companion object {
        const val DEFAULT_DAILY_TARGET = 30_000L
        const val DEFAULT_CAP_CATEGORY = "FOOD_COFFEE"

        /** No "essential" flag exists in the category seed, so the suggestion lives here (D3). */
        val DEFAULT_NO_SPEND_EXCLUSIONS = listOf("FOOD_GROCERIES", "TRANSPORT_FUEL", "EDUCATION_TUITION", "UTILITIES_ELECTRICITY")

        fun byCode(code: String): ChallengeTemplate? = entries.firstOrNull { it.code == code }
    }
}

/** Everything fixed at enrolment (spec §4 "Snapshot"). Later template changes never alter it. */
data class ChallengeSnapshot(
    val templateCode: String,
    val templateVersion: Int,
    val durationDays: Int,
    /** SAVE_DAILY: target per day. */
    val dailyTargetDong: Long? = null,
    /** CATEGORY_CAP: the cap for the whole window. */
    val capDong: Long? = null,
    /** CATEGORY_CAP: the categories counted. */
    val categoryIds: List<String> = emptyList(),
    /** NO_SPEND: categories that do not break the day. */
    val excludedCategoryIds: List<String> = emptyList(),
    val zoneId: String,
    val start: LocalDate,
    /** The end before any pause; pauses extend it. */
    val plannedEnd: LocalDate,
    /** SAVE_DAILY: count only this goal's allocations; null means all goals. */
    val goalId: String? = null,
) {
    val template: ChallengeTemplate? get() = ChallengeTemplate.byCode(templateCode)
}

enum class DayState { PENDING, MET, NOT_MET, UNVERIFIED, PAUSED }

enum class EnrollmentLifecycle { ACTIVE, PAUSED, COMPLETED, NOT_MET, UNVERIFIED, QUIT }

/** A pause from [start] (inclusive) to [end] (inclusive, null while still paused). */
data class PauseRange(val start: LocalDate, val end: LocalDate?)

/** A confirmed expense, already converted to the snapshot zone's local date. */
data class ExpenseFact(val date: LocalDate, val categoryId: String?, val amountDong: Long)

/** A saving entry: ALLOCATE positive, RELEASE negative, on its effective date. */
data class AllocationFact(val date: LocalDate, val goalId: String, val signedDong: Long, val isReversal: Boolean)

data class DayResult(val date: LocalDate, val state: DayState, val measuredDong: Long?, val attested: Boolean)

enum class CapRisk { NONE, NEAR, OVER }

data class Evaluation(
    val days: List<DayResult>,
    /** The last day after pauses are counted. */
    val effectiveEnd: LocalDate,
    val lifecycle: EnrollmentLifecycle,
    val currentStreak: Int,
    val bestStreak: Int,
    val metDays: Int,
    /** CATEGORY_CAP: spent so far in the selected categories. */
    val capSpentDong: Long,
    val capRisk: CapRisk,
    /** CATEGORY_CAP: expenses with no category in the window, shown as a warning (AC27). */
    val uncategorizedCount: Int,
    /** True while closed days may still be attested (until the end + 1 day). */
    val canAttest: Boolean,
    val coverageConfirmed: Boolean,
)
