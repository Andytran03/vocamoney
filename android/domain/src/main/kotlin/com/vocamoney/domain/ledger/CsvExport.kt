package com.vocamoney.domain.ledger

import com.vocamoney.domain.model.CategorySeed
import com.vocamoney.domain.model.EntrySource
import com.vocamoney.domain.model.EntryType
import com.vocamoney.domain.model.PaymentMethod
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * The user's own copy of their ledger (PRD §0 rule 5: export controls). UTF-8 with a BOM so
 * spreadsheet apps show Vietnamese correctly. Amounts are whole đồng, no separators.
 */
object CsvExport {
    private val DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val TIME = DateTimeFormatter.ofPattern("HH:mm")

    val HEADER = listOf("ngay", "gio", "loai", "mo_ta", "so_tien_vnd", "danh_muc", "thanh_toan", "nguon")

    fun build(lines: List<HistoryLine>, zone: ZoneId): String = buildString {
        append('﻿')
        appendLine(HEADER.joinToString(","))
        lines.sortedBy { it.occurredAtUtc }.forEach { line ->
            val at = Instant.ofEpochMilli(line.occurredAtUtc).atZone(zone)
            val row = listOf(
                at.format(DATE),
                at.format(TIME),
                typeName(line.type),
                line.description,
                line.amountDong.toString(),
                categoryName(line.categoryId),
                paymentName(line.paymentMethod),
                sourceName(line.source),
            )
            appendLine(row.joinToString(",") { escape(it) })
        }
    }

    /** RFC 4180 quoting; a leading = + - @ is prefixed so spreadsheets do not run it as a formula. */
    internal fun escape(value: String): String {
        val safe = if (value.isNotEmpty() && value[0] in "=+-@") "'$value" else value
        return if (safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }

    private fun typeName(type: EntryType) = when (type) {
        EntryType.EXPENSE -> "Chi"
        EntryType.INCOME -> "Thu"
        EntryType.TRANSFER -> "Chuyển khoản nội bộ"
    }

    private fun categoryName(id: String?): String = id?.let { CategorySeed.find(it) }?.let {
        if (it.nameVi == "Khác") "${it.parentNameVi} khác" else it.nameVi
    } ?: "Chưa phân loại"

    private fun paymentName(method: PaymentMethod) = when (method) {
        PaymentMethod.CASH -> "Tiền mặt"
        PaymentMethod.BANK -> "Chuyển khoản, thẻ"
        PaymentMethod.OTHER -> "Ví điện tử, khác"
        PaymentMethod.UNKNOWN -> "Chưa rõ"
    }

    private fun sourceName(source: EntrySource) = when (source) {
        EntrySource.VOICE -> "Giọng nói"
        EntrySource.MANUAL -> "Gõ phím"
        EntrySource.BANK -> "Ngân hàng"
    }
}
