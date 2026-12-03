package com.vocamoney.domain.parser

import com.vocamoney.domain.model.AmountVnd
import com.vocamoney.domain.model.EntryType
import com.vocamoney.domain.model.PaymentMethod

/**
 * Turns a transcript into a draft for the user to review (PRD §9). A parser never writes to
 * the ledger: the result is always shown in the preview first.
 */
interface IntentParser {
    /** Short provider name stored on the voice session, e.g. "rules-v1". */
    val name: String

    suspend fun parse(transcript: String, context: ParseContext): ParseResult
}

/** What the parser may know besides the transcript. No account history (PRD §9). */
data class ParseContext(
    val nowUtcMillis: Long,
    val zoneId: String = DEFAULT_ZONE,
) {
    companion object {
        const val DEFAULT_ZONE = "Asia/Ho_Chi_Minh"
    }
}

enum class DraftIntent { EXPENSE, MULTI_EXPENSE, INCOME }

/** Date words the parser recognised. Turned into an instant by [RelativeDateResolver], never by guessing. */
enum class RelativeDate { NONE, TODAY_MORNING, YESTERDAY }

data class DraftItem(
    val description: String,
    val amount: AmountVnd,
    val categoryId: String,
    val type: EntryType,
    val paymentMethod: PaymentMethod,
    /** True when no category keyword matched, so the item landed in UNCATEGORIZED. */
    val categoryGuessed: Boolean,
)

enum class MissingField { AMOUNT }

enum class ClarificationReason {
    /** No amount at all, e.g. "Mua cà phê" (VOI-06, BR-02). */
    AMOUNT_MISSING,

    /** A number without a unit, e.g. "cà phê 35": 35 đồng or 35 nghìn? */
    AMOUNT_AMBIGUOUS,

    /** The amount is zero, negative or above the safeguard (BR-13). */
    AMOUNT_OUT_OF_RANGE,

    /** More items than one preview should hold. */
    TOO_MANY_ITEMS,
}

/** Intents that are understood but belong to later slices. They never create a new entry. */
enum class DeferredIntent {
    /** "85 nghìn vừa chuyển khoản là ăn trưa": link to a bank transaction (L8). */
    LINK_TRANSACTION,

    /** "Sửa cà phê sáng thành 55 nghìn": edit an existing entry (L4). */
    EDIT_TRANSACTION,
}

sealed interface ParseResult {
    data class Draft(
        val intent: DraftIntent,
        val items: List<DraftItem>,
        val relativeDate: RelativeDate,
        val occurredAtUtc: Long,
        /** Things the user named without an amount; shown as rows to fill in, never saved as 0. */
        val itemsMissingAmount: List<String> = emptyList(),
    ) : ParseResult

    data class NeedClarification(
        val reason: ClarificationReason,
        val missing: List<MissingField>,
        /** Best guess at what the user talked about, to pre-fill the question. May be blank. */
        val description: String,
    ) : ParseResult

    data class Deferred(val intent: DeferredIntent, val amount: AmountVnd?) : ParseResult

    /** "Hôm nay tiêu kha khá": nothing specific enough to record (INT-06). */
    data object Unknown : ParseResult
}
