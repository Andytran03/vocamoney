package com.vocamoney.domain.parser

import java.math.BigDecimal

/**
 * Finds VND amounts in Vietnamese text (VOI-04), deterministic and without an LLM (PRD §9):
 * "35k", "35 nghìn", "35.000đ", "1tr5", "15 triệu", "ba mươi lăm ngàn", "hai triệu rưỡi".
 *
 * A number with no unit below 1.000 ("cà phê 35") is reported as ambiguous instead of
 * being read as 35 đồng or 35 nghìn: no amount is invented (BR-02).
 */
object AmountExtractor {

    /** One amount found in the text. [start] and [end] are character offsets, end exclusive. */
    data class Match(val start: Int, val end: Int, val dong: Long)

    data class Result(val amounts: List<Match>, val ambiguous: List<IntRange>)

    fun extract(text: String): Result {
        val tokens = tokenize(text)
        val amounts = mutableListOf<Match>()
        val ambiguous = mutableListOf<IntRange>()
        var i = 0
        while (i < tokens.size) {
            if (!tokens[i].kind.canStartAmount) {
                i++
                continue
            }
            val end = runEnd(text, tokens, i)
            val run = tokens.subList(i, end)
            when (val value = evaluate(run)) {
                null -> {
                    val single = run.singleOrNull()
                    if (single != null && single.kind == Kind.NUMBER) ambiguous += single.start until single.end
                }
                else -> amounts += Match(run.first().start, run.last().end, value)
            }
            i = end
        }
        return Result(amounts, ambiguous)
    }

    /**
     * Reads an amount typed into the preview's amount field. Plain digits are whole đồng there,
     * since the field is labelled in đồng; "35k" and "35 nghìn" also work.
     */
    fun parseField(input: String): Long? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        val digitsOnly = trimmed.replace(Regex("[.,\\s]|đ$|₫$"), "")
        if (digitsOnly.isNotEmpty() && digitsOnly.all { it.isDigit() }) return digitsOnly.toLongOrNull()
        val found = extract(trimmed).amounts.singleOrNull() ?: return null
        // The whole field must be the amount, not "35k và 20k".
        return if (found.start == 0 && trimmed.substring(found.end).isBlank()) found.dong else null
    }

    // ---------------------------------------------------------------------------------------

    internal enum class Kind(val canStartAmount: Boolean) {
        NUMBER(true), DIGIT(true), TEN(true), TENS(false), HUNDRED(false), LINK(false),
        SCALE(false), HALF(false), CURRENCY(false), OTHER(false),
    }

    internal data class Token(val text: String, val start: Int, val end: Int, val kind: Kind, val value: BigDecimal?)

    private val digitWords = mapOf(
        "không" to 0, "một" to 1, "mốt" to 1, "hai" to 2, "ba" to 3, "bốn" to 4, "tư" to 4,
        "năm" to 5, "lăm" to 5, "nhăm" to 5, "sáu" to 6, "bảy" to 7, "bẩy" to 7, "tám" to 8, "chín" to 9,
        // Typed without accents.
        "mot" to 1, "bon" to 4, "nam" to 5, "lam" to 5, "sau" to 6, "bay" to 7, "tam" to 8, "chin" to 9,
    )
    private val scales = mapOf(
        "k" to 1_000L, "nghìn" to 1_000L, "ngàn" to 1_000L, "nghin" to 1_000L, "ngan" to 1_000L,
        "tr" to 1_000_000L, "triệu" to 1_000_000L, "trieu" to 1_000_000L, "củ" to 1_000_000L,
        "tỷ" to 1_000_000_000L, "tỉ" to 1_000_000_000L, "ty" to 1_000_000_000L,
    )
    private val currencies = setOf("đ", "đồng", "vnđ", "vnd", "dong", "d")

    private val tokenRegex = Regex("\\d+(?:[.,]\\d+)*|\\p{L}+")

    internal fun tokenize(text: String): List<Token> {
        val lower = VietnameseText.nfc(text).lowercase()
        return tokenRegex.findAll(lower).map { m ->
            val word = m.value
            val (kind, value) = when {
                word[0].isDigit() -> numberLiteral(word)?.let { Kind.NUMBER to it } ?: (Kind.OTHER to null)
                word in digitWords -> Kind.DIGIT to BigDecimal(digitWords.getValue(word))
                word == "mười" || word == "muoi" -> Kind.TEN to BigDecimal.TEN
                word == "mươi" -> Kind.TENS to null
                word == "trăm" || word == "tram" -> Kind.HUNDRED to null
                word == "linh" || word == "lẻ" || word == "le" -> Kind.LINK to null
                word in scales -> Kind.SCALE to BigDecimal(scales.getValue(word))
                word == "rưỡi" || word == "ruoi" -> Kind.HALF to null
                word in currencies -> Kind.CURRENCY to null
                else -> Kind.OTHER to null
            }
            Token(word, m.range.first, m.range.last + 1, kind, value)
        }.toList()
    }

    /** "35.000" and "1,500" are thousands; "1,5" and "2.25" are decimals; anything else is not a number. */
    private fun numberLiteral(word: String): BigDecimal? {
        val groups = word.split('.', ',')
        if (groups.size == 1) return word.toBigDecimalOrNull()
        if (groups.drop(1).all { it.length == 3 }) return groups.joinToString("").toBigDecimalOrNull()
        if (groups.size == 2 && groups[1].length <= 2) return "${groups[0]}.${groups[1]}".toBigDecimalOrNull()
        return null
    }

    /** Index after the last token of the amount that starts at [from]. Only whitespace may sit between tokens. */
    private fun runEnd(text: String, tokens: List<Token>, from: Int): Int {
        var end = from + 1
        while (end < tokens.size) {
            val prev = tokens[end - 1]
            val next = tokens[end]
            val gap = text.substring(prev.end, next.start)
            if (gap.isNotBlank()) break
            if (next.kind == Kind.OTHER) break
            if (prev.kind == Kind.CURRENCY) break
            // Digits after a unit continue the amount only when written together ("1tr5", "30k5").
            // "rau 30k 2 bó" must not become 30.200.
            if (next.kind == Kind.NUMBER && prev.kind != Kind.NUMBER && gap.isNotEmpty()) break
            if (next.kind == Kind.NUMBER && prev.kind == Kind.NUMBER) break
            end++
        }
        return end
    }

    /** Value of a run of amount tokens, or null if it is not a complete amount. */
    internal fun evaluate(run: List<Token>): Long? {
        val hasUnit = run.any { it.kind == Kind.SCALE || it.kind == Kind.CURRENCY }
        if (!hasUnit) {
            // A bare literal like "35.000" or "50000" is đồng. Small bare numbers are ambiguous,
            // and number words alone ("hai ly") are not amounts.
            val single = run.singleOrNull() ?: return null
            if (single.kind != Kind.NUMBER) return null
            val v = single.value ?: return null
            // Years such as "năm 2026" are not money either.
            val looksLikeYear = v >= BigDecimal(1_900) && v <= BigDecimal(2_100) && '.' !in single.text && ',' !in single.text
            return if (v >= BigDecimal(1_000) && !looksLikeYear) v.toLongExactOrNull() else null
        }

        var total = BigDecimal.ZERO
        var group = BigDecimal.ZERO
        var pending: BigDecimal? = null
        var lastPlace: Long? = null
        var previous: Kind? = null
        var linked = false
        var justAfterPlace = false

        // "ba triệu hai" is 3.200.000 and "trăm hai" is 120: a lone digit right after a place word
        // stands for the next lower place.
        fun pendingValue(): BigDecimal {
            val p = pending ?: return BigDecimal.ZERO
            val place = lastPlace
            val abbreviated = justAfterPlace && !linked && place != null && place >= 100 &&
                p < BigDecimal.TEN && p.stripTrailingZeros().scale() <= 0
            return if (abbreviated) p * BigDecimal(place!! / 10) else p
        }

        for (token in run) {
            when (token.kind) {
                Kind.NUMBER, Kind.DIGIT -> {
                    if (pending != null) return null
                    justAfterPlace = previous == Kind.HUNDRED || previous == Kind.SCALE
                    pending = token.value
                }
                Kind.TEN -> {
                    if (pending != null) return null
                    group += BigDecimal.TEN
                    lastPlace = 10
                }
                Kind.TENS -> {
                    val p = pending ?: return null
                    group += p * BigDecimal.TEN
                    pending = null
                    lastPlace = 10
                }
                Kind.HUNDRED -> {
                    group += (pending ?: BigDecimal.ONE) * BigDecimal(100)
                    pending = null
                    lastPlace = 100
                    linked = false
                }
                Kind.LINK -> linked = true
                Kind.SCALE -> {
                    val scale = token.value!!
                    val amount = group + pendingValue()
                    if (amount.signum() == 0) return null
                    total += amount * scale
                    group = BigDecimal.ZERO
                    pending = null
                    lastPlace = scale.toLong()
                    linked = false
                }
                Kind.HALF -> {
                    val place = lastPlace ?: return null
                    if (pending != null) return null
                    val half = BigDecimal(place).divide(BigDecimal(2))
                    if (place >= 1_000) total += half else group += half
                }
                Kind.CURRENCY -> Unit
                Kind.OTHER -> return null
            }
            if (token.kind != Kind.LINK) previous = token.kind
        }
        val result = total + group + pendingValue()
        if (result.signum() <= 0) return null
        return result.toLongExactOrNull()
    }

    private fun BigDecimal.toLongExactOrNull(): Long? =
        try {
            stripTrailingZeros().longValueExact()
        } catch (e: ArithmeticException) {
            null
        }
}
