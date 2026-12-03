package com.vocamoney.domain.parser

import com.vocamoney.domain.model.AmountVnd
import com.vocamoney.domain.model.CategorySeed
import com.vocamoney.domain.model.EntryType
import com.vocamoney.domain.model.PaymentMethod

/**
 * On-device parser for Vietnamese expense sentences (slice L1). Deterministic: the same
 * transcript and context always give the same draft. Hard sentences go to a cloud model
 * from Sprint 2; this parser stays the first and offline path (PRD §9).
 */
class RuleBasedIntentParser : IntentParser {

    override val name: String = NAME

    override suspend fun parse(transcript: String, context: ParseContext): ParseResult = parseNow(transcript, context)

    fun parseNow(transcript: String, context: ParseContext): ParseResult {
        val text = VietnameseText.nfc(transcript).trim().take(MAX_TRANSCRIPT_CHARS)
        if (text.isBlank()) return ParseResult.Unknown
        val lower = text.lowercase()
        val extraction = AmountExtractor.extract(text)
        val amounts = extraction.amounts

        if (EDIT_START.containsMatchIn(lower)) {
            return ParseResult.Deferred(DeferredIntent.EDIT_TRANSACTION, amounts.lastOrNull()?.let { AmountVnd.of(it.dong) })
        }
        if (isLinkToBankTransaction(lower)) {
            return ParseResult.Deferred(DeferredIntent.LINK_TRANSACTION, amounts.firstOrNull()?.let { AmountVnd.of(it.dong) })
        }

        if (amounts.isEmpty()) {
            // Drop unit-less numbers from the question text: "cà phê 35" asks about "Cà phê".
            val description = cleanDescription(
                extraction.ambiguous.sortedByDescending { it.first }.fold(text) { acc, range -> acc.removeRange(range) },
            )
            return when {
                extraction.ambiguous.isNotEmpty() ->
                    ParseResult.NeedClarification(ClarificationReason.AMOUNT_AMBIGUOUS, listOf(MissingField.AMOUNT), description)
                CategoryMatcher.match(text) != null || PURCHASE_START.containsMatchIn(lower) && description.isNotBlank() ->
                    ParseResult.NeedClarification(ClarificationReason.AMOUNT_MISSING, listOf(MissingField.AMOUNT), description)
                else -> ParseResult.Unknown
            }
        }
        if (amounts.size > MAX_ITEMS) {
            return ParseResult.NeedClarification(ClarificationReason.TOO_MANY_ITEMS, emptyList(), "")
        }
        if (amounts.any { AmountVnd.of(it.dong) == null }) {
            return ParseResult.NeedClarification(
                ClarificationReason.AMOUNT_OUT_OF_RANGE,
                listOf(MissingField.AMOUNT),
                cleanDescription(text.substring(0, amounts.first().start)),
            )
        }

        val income = isIncome(lower)
        val payment = detectPayment(lower)
        val relative = detectDate(lower)
        val layout = descriptionSegments(text, amounts)
        val segments = layout.segments
        val payments = itemPayments(text, amounts, layout.amountFirst, payment)
        val items = amounts.mapIndexed { index, match ->
            val segment = segments[index]
            val matched = CategoryMatcher.match(segment) ?: if (amounts.size == 1) CategoryMatcher.match(text) else null
            val categoryId = when {
                matched == null -> CategorySeed.UNCATEGORIZED
                income && matched != INCOME_SALARY -> CategorySeed.UNCATEGORIZED
                !income && matched == INCOME_SALARY -> CategorySeed.UNCATEGORIZED
                else -> matched
            }
            val description = cleanDescription(segment).ifBlank {
                CategorySeed.find(categoryId)?.takeIf { it.id != CategorySeed.UNCATEGORIZED }?.nameVi
                    ?: if (income) "Khoản thu" else "Khoản chi"
            }
            DraftItem(
                description = description,
                amount = AmountVnd.of(match.dong)!!,
                categoryId = categoryId,
                type = if (income) EntryType.INCOME else EntryType.EXPENSE,
                paymentMethod = payments[index],
                categoryGuessed = categoryId == CategorySeed.UNCATEGORIZED,
            )
        }
        val intent = when {
            income -> DraftIntent.INCOME
            items.size > 1 -> DraftIntent.MULTI_EXPENSE
            else -> DraftIntent.EXPENSE
        }
        // Words after the last amount that name something else ("cà phê 35k và bánh mì") become
        // a row without an amount for the user to fill in, instead of being dropped.
        val missing = if (layout.amountFirst) {
            emptyList()
        } else {
            listOfNotNull(cleanDescription(text.substring(amounts.last().end)).takeIf { it.any(Char::isLetter) && it.length >= 2 })
        }
        return ParseResult.Draft(intent, items, relative, RelativeDateResolver.resolve(relative, context), missing)
    }

    private class Layout(val segments: List<String>, val amountFirst: Boolean)

    /**
     * Payment method per item: the words right after each amount ("rau 30k tiền mặt, thịt 90k
     * chuyển khoản"). When no item names one, the sentence-wide method applies to every item.
     */
    private fun itemPayments(
        text: String,
        amounts: List<AmountExtractor.Match>,
        amountFirst: Boolean,
        sentencePayment: PaymentMethod,
    ): List<PaymentMethod> {
        val zones = amounts.mapIndexed { i, m ->
            val end = if (i + 1 < amounts.size) amounts[i + 1].start else text.length
            if (amountFirst) {
                text.substring(m.end, end)
            } else {
                val after = text.substring(m.end, end)
                val cut = ITEM_SEPARATOR.find(after)?.range?.first ?: after.length
                after.substring(0, cut)
            }
        }
        val perItem = zones.map { detectPayment(it.lowercase()) }
        return if (perItem.all { it == PaymentMethod.UNKNOWN }) amounts.map { sentencePayment } else perItem
    }

    /**
     * The words that describe each amount. Usually the words before it ("cà phê 35k"); when the
     * sentence starts with the amount ("35k cà phê") the words after it.
     */
    private fun descriptionSegments(text: String, amounts: List<AmountExtractor.Match>): Layout {
        val before = amounts.mapIndexed { i, m -> text.substring(if (i == 0) 0 else amounts[i - 1].end, m.start) }
        if (cleanDescription(before.first()).isNotBlank()) return Layout(before, amountFirst = false)
        val after = amounts.mapIndexed { i, m -> text.substring(m.end, if (i + 1 < amounts.size) amounts[i + 1].start else text.length) }
        return if (after.any { cleanDescription(it).isNotBlank() }) Layout(after, amountFirst = true) else Layout(before, amountFirst = false)
    }

    private fun isIncome(lower: String): Boolean {
        if (VietnameseText.containsWord(lower, "trả lương")) return false
        return INCOME_START.containsMatchIn(lower) || INCOME_WORDS.any { VietnameseText.containsWord(lower, it) }
    }

    private fun isLinkToBankTransaction(lower: String): Boolean =
        lower.startsWith("khoản") && VietnameseText.containsWord(lower, "là") ||
            RECENT_TRANSFER.containsMatchIn(lower) && VietnameseText.containsWord(lower, "là")

    private fun detectPayment(lower: String): PaymentMethod = when {
        CASH_WORDS.any { VietnameseText.containsWord(lower, it) } -> PaymentMethod.CASH
        BANK_WORDS.any { VietnameseText.containsWord(lower, it) } -> PaymentMethod.BANK
        WALLET_WORDS.any { VietnameseText.containsWord(lower, it) } -> PaymentMethod.OTHER
        else -> PaymentMethod.UNKNOWN
    }

    private fun detectDate(lower: String): RelativeDate = when {
        YESTERDAY_WORDS.any { VietnameseText.containsWord(lower, it) } -> RelativeDate.YESTERDAY
        VietnameseText.containsWord(lower, "sáng nay") -> RelativeDate.TODAY_MORNING
        else -> RelativeDate.NONE
    }

    companion object {
        const val NAME = "rules-v1"
        const val MAX_ITEMS = 10
        const val MAX_DESCRIPTION_CHARS = 80
        private const val MAX_TRANSCRIPT_CHARS = 500
        private const val INCOME_SALARY = "INCOME_SALARY"

        private val CASH_WORDS = listOf("tiền mặt")
        private val BANK_WORDS = listOf("chuyển khoản", "ck", "quẹt thẻ", "bằng thẻ", "qua thẻ", "thẻ tín dụng")
        private val WALLET_WORDS = listOf("momo", "zalopay", "ví điện tử", "shopeepay")
        private val YESTERDAY_WORDS = listOf("hôm qua", "sáng qua", "trưa qua", "chiều qua", "tối qua", "đêm qua")
        private val DATE_WORDS = YESTERDAY_WORDS + listOf(
            "sáng nay", "trưa nay", "chiều nay", "tối nay", "hôm nay", "hôm kia", "lúc nãy", "ban nãy", "vừa nãy",
        )
        private val INCOME_WORDS = listOf("lương", "tiền thưởng", "được thưởng", "thu nhập", "được trả")

        private fun startPattern(words: List<String>) =
            Regex("^\\s*(?:" + words.joinToString("|") { VietnameseText.wordPattern(it) } + ")", RegexOption.IGNORE_CASE)

        private val EDIT_START = startPattern(listOf("sửa", "đổi", "chỉnh"))
        private val INCOME_START = startPattern(listOf("nhận", "được"))
        private val PURCHASE_START = startPattern(listOf("mua", "trả", "đóng", "đổ", "ăn", "uống"))
        private val RECENT_TRANSFER = Regex(VietnameseText.wordPattern("vừa") + "\\s+(?:mới\\s+)?(?:chuyển khoản|chuyển|ck)")

        private val REMOVABLE_ANYWHERE: List<Regex> = (CASH_WORDS + BANK_WORDS + WALLET_WORDS + DATE_WORDS)
            .sortedByDescending { it.length }
            .map { Regex(VietnameseText.wordPattern(it), RegexOption.IGNORE_CASE) }

        private val LEADING_FILLER = Regex(
            "^(?:[\\s,;.:!?\\-]+|(?:" +
                listOf(
                    "và", "với", "rồi", "thêm", "còn", "cộng", "bằng", "qua",
                    "mua", "nhận", "được", "trả tiền", "trả", "thanh toán", "chi", "tiêu", "đóng", "vừa", "mới",
                ).joinToString("|") { it.replace(" ", "\\s+") } +
                ")(?![\\p{L}\\p{N}]))",
            RegexOption.IGNORE_CASE,
        )
        private val TRAILING_FILLER = Regex(
            "(?:[\\s,;.:!?\\-]+|(?<![\\p{L}\\p{N}])(?:hết|mất|là|giá|tổng|khoảng|tầm|cỡ|bằng|qua|nhé|nha|nhá|ạ|thôi|luôn|và|với|rồi))$",
            RegexOption.IGNORE_CASE,
        )
        private val SPACES = Regex("\\s+")
        private val ITEM_SEPARATOR = Regex("[,;]|" + listOf("và", "với", "rồi", "thêm", "còn").joinToString("|") { VietnameseText.wordPattern(it) }, RegexOption.IGNORE_CASE)

        /** "Sáng nay mua bánh mì " -> "Bánh mì". */
        internal fun cleanDescription(raw: String): String {
            var s = raw
            REMOVABLE_ANYWHERE.forEach { s = it.replace(s, " ") }
            var previous: String
            do {
                previous = s
                s = LEADING_FILLER.replace(s, "")
                s = TRAILING_FILLER.replace(s, "")
            } while (s != previous)
            s = s.replace(SPACES, " ").trim().take(MAX_DESCRIPTION_CHARS).trim()
            return s.replaceFirstChar { it.uppercase() }
        }
    }
}
