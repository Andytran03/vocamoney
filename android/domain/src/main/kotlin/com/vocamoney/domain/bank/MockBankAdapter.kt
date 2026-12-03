package com.vocamoney.domain.bank

import com.vocamoney.domain.model.AmountVnd
import com.vocamoney.domain.parser.VietnameseText
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/**
 * A made-up bank ("Ngân hàng Mẫu") used to build and test the inbox before any real source.
 * Its format is invented and does not copy any real bank:
 *
 *   "TK x1234 -85.000 VND luc 12:30 03/12/2026. ND: THANH TOAN QR QUAN COM. Ma GD MB0001"
 *
 * No real bank is claimed as supported (INV-11).
 */
class MockBankAdapter(private val zone: ZoneId) : BankNotificationAdapter {
    override val sourceId = SOURCE_ID
    override val displayName = "Ngân hàng Mẫu (giả lập)"
    override val packages = setOf(PACKAGE)

    override fun parse(notification: RawBankNotification): BankParse {
        val raw = notification.text
        if (raw.length > MAX_TEXT) return BankParse.Ignored(IgnoreReason.TOO_LONG)
        val folded = VietnameseText.fold(raw)
        if (OTP.containsMatchIn(folded)) return BankParse.Ignored(IgnoreReason.OTP)
        if (FAILED.containsMatchIn(folded)) return BankParse.Ignored(IgnoreReason.FAILED)
        val amountMatch = AMOUNT.find(raw)
        if (amountMatch == null) {
            return BankParse.Ignored(if (PROMO.containsMatchIn(folded)) IgnoreReason.PROMOTION else IgnoreReason.NOT_A_TRANSACTION)
        }
        if (PROMO.containsMatchIn(folded) && !ACCOUNT.containsMatchIn(folded)) return BankParse.Ignored(IgnoreReason.PROMOTION)

        val direction = when (amountMatch.groupValues[1]) {
            "-" -> BankDirection.OUTFLOW
            "+" -> BankDirection.INFLOW
            else -> BankDirection.UNKNOWN
        }
        val digits = amountMatch.groupValues[2].filter { it.isDigit() }
        val amount = digits.takeIf { it.length in 1..12 }?.toLong()?.takeIf { AmountVnd.of(it) != null }
        return BankParse.Transaction(
            sourceId = sourceId,
            direction = direction,
            amountDong = amount,
            occurredAtUtc = occurredAt(folded),
            counterparty = CONTENT.find(raw)?.groupValues?.get(1)?.let(::cleanText),
            reference = REFERENCE.find(folded)?.groupValues?.get(1)?.uppercase(),
        )
    }

    private fun occurredAt(folded: String): Long? {
        val m = TIME.find(folded) ?: return null
        return try {
            LocalDateTime.parse("${m.groupValues[1].padStart(2, '0')}:${m.groupValues[2]} ${m.groupValues[3]}", FORMAT)
                .atZone(zone).toInstant().toEpochMilli()
        } catch (_: DateTimeParseException) {
            null
        }
    }

    companion object {
        const val SOURCE_ID = "mock"
        const val PACKAGE = "com.vocamoney.mockbank"
        const val MAX_TEXT = 1_000
        private const val MAX_COUNTERPARTY = 60

        private val FORMAT = DateTimeFormatter.ofPattern("HH:mm dd/MM/uuuu")
        private val OTP = Regex("\\botp\\b|ma xac (?:thuc|nhan)")
        private val FAILED = Regex("khong thanh cong|that bai|bi tu choi")
        private val PROMO = Regex("uu dai|khuyen mai|hoan tien|giam gia")
        private val ACCOUNT = Regex("\\btk\\b")
        private val AMOUNT = Regex("(?<![\\w.,])([+-]?)\\s?(\\d{1,3}(?:[.,]\\d{3})+|\\d{1,12})\\s?(?:VND|vnd|đ)\\b")
        private val TIME = Regex("luc (\\d{1,2}):(\\d{2}) (\\d{2}/\\d{2}/\\d{4})")
        private val REFERENCE = Regex("ma gd:?\\s*([a-z0-9]{4,20})\\b")
        private val CONTENT = Regex("ND:\\s*(.+?)(?:\\.\\s*Ma GD|\\.\\s*Mã GD|$)")

        /** Keeps the text as plain words: no control characters, no markup, short (INV-10). */
        fun cleanText(text: String): String? = text
            .replace(Regex("[\\p{Cntrl}<>\"'`{}\\\\]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(MAX_COUNTERPARTY)
            .ifBlank { null }
    }
}
