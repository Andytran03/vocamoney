package com.vocamoney.domain.ledger

import com.vocamoney.domain.model.EntrySource
import com.vocamoney.domain.model.EntryType
import com.vocamoney.domain.model.PaymentMethod
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** A confirmed ledger entry as the history list shows it. */
data class HistoryLine(
    val id: String,
    val description: String,
    val amountDong: Long,
    val type: EntryType,
    val categoryId: String?,
    val paymentMethod: PaymentMethod,
    val source: EntrySource,
    val occurredAtUtc: Long,
)

data class DayGroup(val date: LocalDate, val label: String, val lines: List<HistoryLine>)

/** Grouping and labels for the history list and the month total, in the user's time zone. */
object HistoryGrouping {
    private val DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy")
    private val TIME = DateTimeFormatter.ofPattern("HH:mm")

    fun groupByDay(lines: List<HistoryLine>, nowUtcMillis: Long, zone: ZoneId): List<DayGroup> {
        val today = localDate(nowUtcMillis, zone)
        return lines
            .sortedByDescending { it.occurredAtUtc }
            .groupBy { localDate(it.occurredAtUtc, zone) }
            .map { (date, dayLines) -> DayGroup(date, dayLabel(date, today), dayLines) }
    }

    fun dayLabel(date: LocalDate, today: LocalDate): String = when (date) {
        today -> "Hôm nay"
        today.minusDays(1) -> "Hôm qua"
        else -> date.format(DATE)
    }

    fun timeLabel(utcMillis: Long, zone: ZoneId): String = Instant.ofEpochMilli(utcMillis).atZone(zone).format(TIME)

    /**
     * Spending in the current calendar month. Income and transfers between own accounts are not
     * spending (LED-05). Full reports arrive in slice L5.
     */
    fun expenseTotalInMonth(lines: List<HistoryLine>, nowUtcMillis: Long, zone: ZoneId): Long =
        expensesInMonth(lines, nowUtcMillis, zone).sumOf { it.amountDong }

    fun expensesInMonth(lines: List<HistoryLine>, nowUtcMillis: Long, zone: ZoneId): List<HistoryLine> {
        val today = localDate(nowUtcMillis, zone)
        return lines
            .filter { it.type == EntryType.EXPENSE }
            .filter { localDate(it.occurredAtUtc, zone).let { d -> d.year == today.year && d.month == today.month } }
    }

    private fun localDate(utcMillis: Long, zone: ZoneId): LocalDate = Instant.ofEpochMilli(utcMillis).atZone(zone).toLocalDate()
}
