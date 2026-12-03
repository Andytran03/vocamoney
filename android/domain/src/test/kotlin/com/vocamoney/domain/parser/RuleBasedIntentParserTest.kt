package com.vocamoney.domain.parser

import com.vocamoney.domain.model.CategorySeed
import com.vocamoney.domain.model.EntryType
import com.vocamoney.domain.model.PaymentMethod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class RuleBasedIntentParserTest {
    private val parser = RuleBasedIntentParser()
    private val context = ParseContext(nowUtcMillis = NOW)

    private fun draft(text: String) = parser.parseNow(text, context) as ParseResult.Draft

    @Test fun amountFirstSentence() {
        val item = draft("35k cà phê").items.single()
        assertEquals("Cà phê", item.description)
        assertEquals("FOOD_COFFEE", item.categoryId)
    }

    @Test fun typedWithoutAccents() {
        val item = draft("mua ca phe 35k").items.single()
        assertEquals("FOOD_COFFEE", item.categoryId)
        assertEquals("Ca phe", item.description)
    }

    @Test fun fishDoesNotMatchCoffee() {
        assertEquals("FOOD_GROCERIES", draft("mua cá 80k").items.single().categoryId)
        assertEquals("FOOD_COFFEE", draft("cà phê 20k").items.single().categoryId)
    }

    @Test fun unknownWordsGoToUncategorizedForReview() {
        val item = draft("Mua quà sinh nhật 200k").items.single()
        assertEquals(CategorySeed.UNCATEGORIZED, item.categoryId)
        assertTrue(item.categoryGuessed)
        assertEquals("Quà sinh nhật", item.description)
    }

    @Test fun payingSalaryIsAnExpense() {
        val item = draft("Trả lương giúp việc 5 triệu").items.single()
        assertEquals(EntryType.EXPENSE, item.type)
        assertEquals(CategorySeed.UNCATEGORIZED, item.categoryId)
    }

    @Test fun paymentMethods() {
        assertEquals(PaymentMethod.CASH, draft("Ăn trưa 45k tiền mặt").items.single().paymentMethod)
        assertEquals(PaymentMethod.BANK, draft("Học phí 2 triệu chuyển khoản").items.single().paymentMethod)
        assertEquals("Học phí", draft("Đóng học phí 2 triệu chuyển khoản").items.single().description)
    }

    @Test fun yesterdayIsOneDayBeforeNow() {
        val result = draft("Hôm qua ăn trưa 45k")
        assertEquals(RelativeDate.YESTERDAY, result.relativeDate)
        assertEquals(NOW - 86_400_000L, result.occurredAtUtc)
        assertEquals("Ăn trưa", result.items.single().description)
    }

    @Test fun thisMorningSaidInTheAfternoonIsEightAm() {
        val result = draft("Sáng nay bánh mì 25k")
        val local = Instant.ofEpochMilli(result.occurredAtUtc).atZone(ZoneId.of("Asia/Ho_Chi_Minh"))
        assertEquals(8, local.hour)
        assertEquals(3, local.dayOfMonth)
    }

    @Test fun ambiguousSmallNumberAsksInsteadOfGuessing() {
        val result = parser.parseNow("cà phê 35", context)
        assertTrue(result is ParseResult.NeedClarification)
        assertEquals(ClarificationReason.AMOUNT_AMBIGUOUS, (result as ParseResult.NeedClarification).reason)
        assertEquals("Cà phê", result.description)
    }

    @Test fun absurdAmountIsNotDrafted() {
        val result = parser.parseNow("mua nhà 500 tỷ", context)
        assertEquals(ClarificationReason.AMOUNT_OUT_OF_RANGE, (result as ParseResult.NeedClarification).reason)
    }

    @Test fun blankIsUnknown() {
        assertEquals(ParseResult.Unknown, parser.parseNow("   ", context))
    }

    @Test fun sameInputSameOutput() {
        assertEquals(parser.parseNow("Mua rau 30k và thịt 90k", context), parser.parseNow("Mua rau 30k và thịt 90k", context))
    }

    private companion object {
        /** 2026-12-03 14:00 in Hà Nội. */
        const val NOW = 1_796_281_200_000L
    }
}
