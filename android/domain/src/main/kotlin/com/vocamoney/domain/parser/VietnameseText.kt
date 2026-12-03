package com.vocamoney.domain.parser

import java.text.Normalizer

internal object VietnameseText {
    private val combiningMarks = Regex("\\p{Mn}+")

    /** Lowercase without tone marks, "đ" becomes "d". Used only for matching typed text with no accents. */
    fun fold(text: String): String =
        Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
            .replace(combiningMarks, "")
            .replace('đ', 'd')

    /** Canonical composed form, so "cà phê" typed on different keyboards compares equal. */
    fun nfc(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFC)

    fun hasToneMarks(text: String): Boolean = fold(text) != text.lowercase()

    /** Whole-word, case-insensitive pattern for a phrase. Spaces in the phrase match any whitespace. */
    fun wordPattern(phrase: String): String =
        "(?<![\\p{L}\\p{N}])" + phrase.split(' ').joinToString("\\s+") { Regex.escape(it) } + "(?![\\p{L}\\p{N}])"

    fun containsWord(text: String, phrase: String): Boolean =
        Regex(wordPattern(phrase), RegexOption.IGNORE_CASE).containsMatchIn(text)
}
