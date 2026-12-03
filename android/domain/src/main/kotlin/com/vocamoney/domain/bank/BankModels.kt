package com.vocamoney.domain.bank

/*
 * Bank notifications (slices L7–L8, PRD Epic C). Everything here is optional: the app works the
 * same with no bank source. A notification is an untrusted string (BR-11): it is parsed into a few
 * typed fields and the raw text is dropped. Nothing is ever executed or opened from it.
 */

enum class BankDirection { INFLOW, OUTFLOW, UNKNOWN }

/** Independent from ledger status (PRD §8). Only the user moves a transaction out of review. */
enum class BankTxStatus {
    /** Waiting in the inbox. Never counted in totals. */
    PENDING_REVIEW,

    /** Turned into one or more ledger entries by the user. */
    LINKED,

    /** Money between the user's own accounts: not spending (BR-06). */
    TRANSFER,

    /** The user chose to ignore it. */
    IGNORED,
}

/** One notification as the platform delivered it. [packageName] decides which adapter may read it. */
data class RawBankNotification(
    val packageName: String,
    val title: String?,
    val text: String,
    val postedAtUtc: Long,
)

enum class IgnoreReason { SOURCE_OFF, NOT_ALLOWLISTED, OTP, PROMOTION, FAILED, NOT_A_TRANSACTION, TOO_LONG }

sealed interface BankParse {
    /**
     * A transaction. Fields the notification did not state stay null and are never guessed
     * (TC-26); such a transaction stays in review.
     */
    data class Transaction(
        val sourceId: String,
        val direction: BankDirection,
        val amountDong: Long?,
        val occurredAtUtc: Long?,
        val counterparty: String?,
        val reference: String?,
    ) : BankParse {
        val complete: Boolean get() = direction != BankDirection.UNKNOWN && amountDong != null && occurredAtUtc != null
    }

    data class Ignored(val reason: IgnoreReason) : BankParse
}

/** One adapter per source app. Adding a real bank is a new adapter plus fixtures (L9, Gate 1). */
interface BankNotificationAdapter {
    /** Stable id stored on each transaction, e.g. "mock". */
    val sourceId: String

    /** User-facing name. A mock source says so. */
    val displayName: String

    /** Only notifications from these packages reach [parse] (BNK-02). */
    val packages: Set<String>

    fun parse(notification: RawBankNotification): BankParse
}
