package com.vocamoney.domain.ledger

import com.vocamoney.domain.model.EntrySource
import com.vocamoney.domain.model.EntryType
import com.vocamoney.domain.model.PaymentMethod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class LedgerModelsTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")

    private fun item(amount: String, description: String = "Cà phê", category: String = "FOOD_COFFEE", type: EntryType = EntryType.EXPENSE) =
        EditableItem(description, amount, category, type, PaymentMethod.UNKNOWN)

    @Test fun editedAmountsMustParse() {
        assertEquals(35_000L, item("35k").amount?.dong)
        assertNull(item("").amount)
        assertNull(item("0").amount)
        assertFalse(item("abc").isValid)
        assertTrue(item("35000").isValid)
    }

    @Test fun descriptionAndCategoryAreChecked() {
        assertFalse(item("35000", description = "  ").isValid)
        assertFalse(item("35000", category = "NOT_A_CATEGORY").isValid)
        // An expense cannot sit in the salary category, and income cannot sit in coffee.
        assertFalse(item("35000", category = "INCOME_SALARY").isValid)
        assertFalse(item("35000", type = EntryType.INCOME).isValid)
        assertTrue(item("35000", category = "UNCATEGORIZED", type = EntryType.INCOME).isValid)
    }

    @Test fun totalIsNullWhileAnyRowIsInvalid() {
        assertEquals(120_000L, DraftTotals.total(listOf(item("30k"), item("90000"))))
        assertNull(DraftTotals.total(listOf(item("30k"), item("9x"))))
        assertNull(DraftTotals.total(emptyList()))
        assertFalse(DraftTotals.canSave(listOf(item(""))))
    }

    @Test fun historyGroupsByLocalDayNewestFirst() {
        val lines = listOf(
            line("a", NOW - 3_600_000L),
            line("b", NOW - 86_400_000L),
            line("c", NOW - 10 * 86_400_000L),
        )
        val groups = HistoryGrouping.groupByDay(lines, NOW, zone)
        assertEquals(listOf("Hôm nay", "Hôm qua", "23/11/2026"), groups.map { it.label })
        assertEquals("13:00", HistoryGrouping.timeLabel(NOW - 3_600_000L, zone))
    }

    @Test fun monthTotalCountsOnlyThisMonthsExpenses() {
        val lines = listOf(
            line("a", NOW, 35_000L),
            line("b", NOW, 15_000_000L, EntryType.INCOME),
            line("c", NOW, 500_000L, EntryType.TRANSFER),
            line("d", NOW - 5 * 86_400_000L, 90_000L), // 28/11, last month
        )
        assertEquals(35_000L, HistoryGrouping.expenseTotalInMonth(lines, NOW, zone))
    }

    private fun line(id: String, at: Long, amount: Long = 10_000L, type: EntryType = EntryType.EXPENSE) =
        HistoryLine(id, "x", amount, type, null, PaymentMethod.UNKNOWN, EntrySource.VOICE, at)

    private companion object {
        /** 2026-12-03 14:00 in Hà Nội. */
        const val NOW = 1_796_281_200_000L
    }
}
