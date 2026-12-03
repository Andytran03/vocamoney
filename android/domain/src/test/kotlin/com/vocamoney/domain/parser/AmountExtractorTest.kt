package com.vocamoney.domain.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AmountExtractorTest {
    private fun amounts(text: String) = AmountExtractor.extract(text).amounts.map { it.dong }

    @Test fun digitsWithUnits() {
        assertEquals(listOf(35_000L), amounts("Mua cà phê 35k"))
        assertEquals(listOf(35_000L), amounts("cà phê 35 K"))
        assertEquals(listOf(35_000L), amounts("cà phê 35 nghìn"))
        assertEquals(listOf(35_000L), amounts("cà phê 35 ngàn"))
        assertEquals(listOf(35_000L), amounts("cà phê 35.000đ"))
        assertEquals(listOf(35_000L), amounts("cà phê 35.000 đồng"))
        assertEquals(listOf(35_000L), amounts("cà phê 35000"))
        assertEquals(listOf(15_000_000L), amounts("Nhận lương 15 triệu"))
        assertEquals(listOf(1_500_000L), amounts("tiền nhà 1tr5"))
        assertEquals(listOf(1_500_000L), amounts("tiền nhà 1,5 triệu"))
        assertEquals(listOf(2_000_000_000L), amounts("mua đất 2 tỷ"))
    }

    @Test fun spokenNumbers() {
        assertEquals(listOf(35_000L), amounts("ba mươi lăm ngàn"))
        assertEquals(listOf(50_000L), amounts("Đổ xăng năm mươi nghìn"))
        assertEquals(listOf(15_000L), amounts("mười lăm nghìn"))
        assertEquals(listOf(120_000L), amounts("một trăm hai mươi nghìn"))
        assertEquals(listOf(105_000L), amounts("một trăm linh năm nghìn"))
        assertEquals(listOf(2_500_000L), amounts("hai triệu rưỡi"))
        assertEquals(listOf(3_200_000L), amounts("ba triệu hai"))
        assertEquals(listOf(1_250_000L), amounts("một triệu hai trăm năm mươi nghìn"))
        assertEquals(listOf(21_000L), amounts("hai mươi mốt nghìn"))
        assertEquals(listOf(24_000L), amounts("hai mươi tư nghìn"))
    }

    @Test fun severalAmounts() {
        assertEquals(listOf(30_000L, 90_000L), amounts("Mua rau 30k và thịt 90k"))
        assertEquals(listOf(30_000L, 90_000L), amounts("rau 30k, thịt 90k"))
    }

    @Test fun numberWordsWithoutUnitAreNotMoney() {
        assertEquals(emptyList<Long>(), amounts("mua hai ly cà phê"))
        assertEquals(emptyList<Long>(), amounts("học phí năm nay"))
        assertEquals(listOf(70_000L), amounts("hai ly cà phê 70k"))
        assertEquals(listOf(30_000L), amounts("rau 30k 2 bó"))
    }

    @Test fun smallBareNumbersAreAmbiguousNotGuessed() {
        val result = AmountExtractor.extract("cà phê 35")
        assertTrue(result.amounts.isEmpty())
        assertEquals(1, result.ambiguous.size)
        assertTrue(AmountExtractor.extract("học phí năm 2026").amounts.isEmpty())
    }

    @Test fun offsetsPointAtTheAmount() {
        val text = "Mua cà phê 35 nghìn."
        val match = AmountExtractor.extract(text).amounts.single()
        assertEquals("35 nghìn", text.substring(match.start, match.end))
    }

    @Test fun amountField() {
        assertEquals(35_000L, AmountExtractor.parseField("35000"))
        assertEquals(35_000L, AmountExtractor.parseField("35.000"))
        assertEquals(35_000L, AmountExtractor.parseField("35k"))
        assertEquals(35_000L, AmountExtractor.parseField(" 35 nghìn "))
        assertEquals(35L, AmountExtractor.parseField("35"))
        assertNull(AmountExtractor.parseField(""))
        assertNull(AmountExtractor.parseField("abc"))
        assertNull(AmountExtractor.parseField("35k và 20k"))
    }
}
