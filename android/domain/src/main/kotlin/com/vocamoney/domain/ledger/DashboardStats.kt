package com.vocamoney.domain.ledger

import com.vocamoney.domain.model.CategorySeed
import com.vocamoney.domain.model.EntryType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class CategoryShare(val categoryId: String, val totalDong: Long, val count: Int, val percent: Int)

data class DayTotal(val date: LocalDate, val expenseDong: Long)

/** Everything the overview shows (LED-04), computed from confirmed entries only. */
data class DashboardStats(
    val todayExpense: Long,
    val monthExpense: Long,
    val monthIncome: Long,
    val monthExpenseCount: Int,
    /** Spending by category this month, largest first. */
    val byCategory: List<CategoryShare>,
    /** The last 7 days including today, oldest first. */
    val lastSevenDays: List<DayTotal>,
) {
    val monthNet: Long get() = monthIncome - monthExpense

    companion object {
        val EMPTY = DashboardStats(0, 0, 0, 0, emptyList(), emptyList())

        /**
         * Expenses count as spending; income is shown apart; transfers between own accounts
         * are neither (LED-05). [lines] must already be confirmed-only, so drafts and deleted
         * entries never count (LED-04).
         */
        fun compute(lines: List<HistoryLine>, nowUtcMillis: Long, zone: ZoneId): DashboardStats {
            val today = date(nowUtcMillis, zone)
            val inMonth = lines.filter { date(it.occurredAtUtc, zone).let { d -> d.year == today.year && d.month == today.month } }
            val expenses = inMonth.filter { it.type == EntryType.EXPENSE }
            val monthExpense = expenses.sumOf { it.amountDong }
            val byCategory = expenses
                .groupBy { it.categoryId ?: CategorySeed.UNCATEGORIZED }
                .map { (id, rows) -> id to rows }
                .map { (id, rows) ->
                    val total = rows.sumOf { it.amountDong }
                    CategoryShare(id, total, rows.size, percentOf(total, monthExpense))
                }
                .sortedWith(compareByDescending<CategoryShare> { it.totalDong }.thenBy { it.categoryId })
            val week = (6 downTo 0).map { today.minusDays(it.toLong()) }
            val expenseByDay = lines.filter { it.type == EntryType.EXPENSE }.groupBy { date(it.occurredAtUtc, zone) }
            return DashboardStats(
                todayExpense = expenseByDay[today].orEmpty().sumOf { it.amountDong },
                monthExpense = monthExpense,
                monthIncome = inMonth.filter { it.type == EntryType.INCOME }.sumOf { it.amountDong },
                monthExpenseCount = expenses.size,
                byCategory = byCategory,
                lastSevenDays = week.map { d -> DayTotal(d, expenseByDay[d].orEmpty().sumOf { it.amountDong }) },
            )
        }

        /** Whole percent, rounded half up; 0 when there is nothing to divide. */
        internal fun percentOf(part: Long, whole: Long): Int =
            if (whole <= 0) 0 else ((part * 200 + whole) / (2 * whole)).toInt()

        private fun date(utcMillis: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(utcMillis).atZone(zone).toLocalDate()
    }
}
