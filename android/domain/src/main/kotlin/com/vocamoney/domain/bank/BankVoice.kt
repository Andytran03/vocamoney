package com.vocamoney.domain.bank

import com.vocamoney.domain.ledger.EditableItem
import com.vocamoney.domain.model.EntryType
import com.vocamoney.domain.model.PaymentMethod
import com.vocamoney.domain.parser.VietnameseText

/** Voice + bank (slice L8). The amount always comes from the bank, never from a guess (BR-02, BR-03). */
object BankVoice {
    private val LINK_WORDS = listOf(
        Regex(VietnameseText.wordPattern("vừa") + "\\s+(?:mới\\s+)?(?:chuyển khoản|chuyển|ck|thanh toán|trả)", RegexOption.IGNORE_CASE),
        Regex("^\\s*" + VietnameseText.wordPattern("khoản"), RegexOption.IGNORE_CASE),
        Regex(VietnameseText.wordPattern("là"), RegexOption.IGNORE_CASE),
    )
    private val FILLER_START = Regex("^\\s*(?:tiền|cho|để)\\s+", RegexOption.IGNORE_CASE)

    /** "85 nghìn vừa chuyển khoản là ăn trưa" → "85 nghìn ăn trưa", ready for the expense parser. */
    fun stripLinkWords(transcript: String): String =
        LINK_WORDS.fold(VietnameseText.nfc(transcript)) { text, regex -> regex.replace(text, " ") }
            .replace(Regex("\\s+"), " ")
            .trim()

    fun entryType(direction: BankDirection): EntryType =
        if (direction == BankDirection.INFLOW) EntryType.INCOME else EntryType.EXPENSE

    /**
     * Rows for a transaction opened from the inbox. A sentence with no amount ("Tiền ăn trưa")
     * becomes one row with the bank amount. Spoken rows keep their amounts so they can be split;
     * a single row always takes the bank amount.
     */
    fun rows(transcript: String, spoken: List<EditableItem>, bankAmountDong: Long, direction: BankDirection): List<EditableItem> {
        val type = entryType(direction)
        val base = spoken.ifEmpty {
            val words = FILLER_START.replace(stripLinkWords(transcript), "").trim().ifBlank { transcript.trim() }
            listOf(EditableItem.blank(type, words.replaceFirstChar { it.uppercase() }.take(80)))
        }.map { it.copy(type = type, paymentMethod = PaymentMethod.BANK) }
        val amounts = BankAllocation.fit(bankAmountDong, base.map { it.amount?.dong ?: 0L })
        return base.mapIndexed { i, row -> if (base.size == 1) row.copy(amountText = amounts[i].toString()) else row }
    }

    /** The amount the user said for a single row, when it differs from the bank's (BNK-07). */
    fun conflict(spoken: List<EditableItem>, bankAmountDong: Long): Long? =
        spoken.singleOrNull()?.amount?.dong?.takeIf { it != bankAmountDong }
}
