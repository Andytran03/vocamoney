package com.vocamoney.domain.bank

import com.vocamoney.domain.ledger.EditableItem
import com.vocamoney.domain.model.PaymentMethod
import com.vocamoney.domain.parser.ParseContext
import com.vocamoney.domain.parser.ParseResult
import com.vocamoney.domain.parser.RuleBasedIntentParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BankVoiceTest {
    private val parser = RuleBasedIntentParser()
    private fun parse(text: String) = parser.parseNow(text, ParseContext(nowUtcMillis = 1_764_000_000_000))

    // PRD fixture: "85 nghìn vừa chuyển khoản là ăn trưa" → LINK_TRANSACTION, then a lunch row of 85k.
    @Test fun linkSentenceBecomesADraft() {
        val text = "85 nghìn vừa chuyển khoản là ăn trưa"
        assertEquals(ParseResult.Deferred::class, parse(text)::class)
        val draft = parse(BankVoice.stripLinkWords(text)) as ParseResult.Draft
        assertEquals(85_000L, draft.items.single().amount.dong)
        assertEquals("FOOD_LUNCH", draft.items.single().categoryId)
    }

    // UF-03: "Tiền ăn trưa" with a known 85k transaction.
    @Test fun amountComesFromTheBank() {
        val rows = BankVoice.rows("Tiền ăn trưa", emptyList(), 85_000, BankDirection.OUTFLOW)
        assertEquals(1, rows.size)
        assertEquals(85_000L, rows.single().amount!!.dong)
        assertEquals("FOOD_LUNCH", rows.single().categoryId)
        assertEquals(PaymentMethod.BANK, rows.single().paymentMethod)
    }

    // BNK-07 / TC-08: a different spoken amount is shown, the bank amount wins.
    @Test fun conflictKeepsTheBankAmount() {
        val spoken = (parse("ăn trưa 90 nghìn") as ParseResult.Draft).items.map(EditableItem::from)
        assertEquals(90_000L, BankVoice.conflict(spoken, 85_000))
        assertEquals(85_000L, BankVoice.rows("ăn trưa 90 nghìn", spoken, 85_000, BankDirection.OUTFLOW).single().amount!!.dong)
        assertNull(BankVoice.conflict(spoken, 90_000))
    }

    @Test fun splitKeepsSpokenAmounts() {
        val spoken = (parse("cà phê 30k và cơm trưa 90k") as ParseResult.Draft).items.map(EditableItem::from)
        val rows = BankVoice.rows("", spoken, 120_000, BankDirection.OUTFLOW)
        assertEquals(listOf(30_000L, 90_000L), rows.map { it.amount!!.dong })
    }
}
