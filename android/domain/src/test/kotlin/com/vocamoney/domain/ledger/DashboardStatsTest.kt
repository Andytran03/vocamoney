package com.vocamoney.domain.ledger

import com.vocamoney.domain.model.EntrySource
import com.vocamoney.domain.model.EntryType
import com.vocamoney.domain.model.PaymentMethod
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId

class DashboardStatsTest {
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private val day = 86_400_000L

    private fun line(amount: Long, category: String?, at: Long = NOW, type: EntryType = EntryType.EXPENSE) =
        HistoryLine("id$amount$at", "x", amount, type, category, PaymentMethod.UNKNOWN, EntrySource.VOICE, at)

    @Test fun totalsSplitByTypeAndPeriod() {
        val stats = DashboardStats.compute(
            listOf(
                line(35_000, "FOOD_COFFEE"),
                line(90_000, "FOOD_GROCERIES", NOW - day),
                line(15_000_000, "INCOME_SALARY", type = EntryType.INCOME),
                line(2_000_000, null, type = EntryType.TRANSFER),
                line(50_000, "TRANSPORT_FUEL", NOW - 5 * day), // 28/11: last month, still in the 7-day chart
            ),
            NOW,
            zone,
        )
        assertEquals(35_000L, stats.todayExpense)
        assertEquals(125_000L, stats.monthExpense)
        assertEquals(15_000_000L, stats.monthIncome)
        assertEquals(2, stats.monthExpenseCount)
        assertEquals(15_000_000L - 125_000L, stats.monthNet)
        assertEquals(7, stats.lastSevenDays.size)
        assertEquals(35_000L, stats.lastSevenDays.last().expenseDong)
        assertEquals(50_000L, stats.lastSevenDays[1].expenseDong)
        assertEquals(175_000L, stats.lastSevenDays.sumOf { it.expenseDong })
    }

    @Test fun categoriesLargestFirstWithPercents() {
        val stats = DashboardStats.compute(
            listOf(line(30_000, "FOOD_GROCERIES"), line(90_000, "FOOD_GROCERIES", NOW - 1), line(80_000, "FOOD_COFFEE"), line(0 + 1, null)),
            NOW,
            zone,
        )
        assertEquals(listOf("FOOD_GROCERIES", "FOOD_COFFEE", "UNCATEGORIZED"), stats.byCategory.map { it.categoryId })
        assertEquals(listOf(60, 40, 0), stats.byCategory.map { it.percent })
        assertEquals(2, stats.byCategory.first().count)
    }

    @Test fun emptyIsZero() {
        val stats = DashboardStats.compute(emptyList(), NOW, zone)
        assertEquals(0L, stats.monthExpense)
        assertEquals(0, DashboardStats.percentOf(5, 0))
        assertEquals(7, stats.lastSevenDays.size)
    }

    private companion object {
        const val NOW = 1_796_281_200_000L
    }
}
