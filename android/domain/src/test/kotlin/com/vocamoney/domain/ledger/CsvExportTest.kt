package com.vocamoney.domain.ledger

import com.vocamoney.domain.model.EntrySource
import com.vocamoney.domain.model.EntryType
import com.vocamoney.domain.model.PaymentMethod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class CsvExportTest {
    @Test fun rowsAreOldestFirstWithVietnameseLabels() {
        val csv = CsvExport.build(
            listOf(
                HistoryLine("b", "Lương", 15_000_000, EntryType.INCOME, "INCOME_SALARY", PaymentMethod.BANK, EntrySource.VOICE, NOW),
                HistoryLine("a", "Cà phê, sữa", 35_000, EntryType.EXPENSE, "FOOD_COFFEE", PaymentMethod.CASH, EntrySource.MANUAL, NOW - 3_600_000),
            ),
            ZoneId.of("Asia/Ho_Chi_Minh"),
        )
        assertTrue(csv.startsWith("﻿ngay,gio,loai"))
        val rows = csv.removePrefix("﻿").trim().lines()
        assertEquals(3, rows.size)
        assertEquals("2026-12-03,13:00,Chi,\"Cà phê, sữa\",35000,Cà phê,Tiền mặt,Gõ phím", rows[1])
        assertEquals("2026-12-03,14:00,Thu,Lương,15000000,Tiền lương,\"Chuyển khoản, thẻ\",Giọng nói", rows[2])
    }

    @Test fun formulasAndQuotesAreNeutralised() {
        assertEquals("'=SUM(A1)", CsvExport.escape("=SUM(A1)"))
        assertEquals("\"a \"\"b\"\"\"", CsvExport.escape("a \"b\""))
    }

    private companion object {
        const val NOW = 1_796_281_200_000L
    }
}
