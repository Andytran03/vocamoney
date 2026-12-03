package com.vocamoney.domain.parser

import com.vocamoney.domain.model.CategorySeed

/**
 * Maps words to the stable system category IDs (PRD §8). Unknown words fall back to
 * UNCATEGORIZED for review, never to a made-up category (PRD §9, validation step 3).
 */
object CategoryMatcher {

    /** Checked longest phrase first, so "ăn trưa" wins over a shorter match. */
    private val keywords: List<Pair<String, String>> = listOf(
        "FOOD_COFFEE" to listOf("cà phê", "cafe", "cafê", "coffee", "cf", "bạc xỉu", "nâu đá", "đen đá", "trà sữa", "trà đá"),
        "FOOD_BREAKFAST" to listOf("bánh mì", "ăn sáng", "bữa sáng", "xôi", "bánh cuốn", "điểm tâm"),
        "FOOD_LUNCH" to listOf("ăn trưa", "bữa trưa", "cơm trưa", "cơm văn phòng"),
        "FOOD_GROCERIES" to listOf(
            "đi chợ", "chợ", "rau", "thịt", "cá", "trứng", "gạo", "sữa", "hoa quả", "trái cây", "siêu thị", "tạp hóa",
        ),
        "TRANSPORT_FUEL" to listOf("xăng", "đổ xăng", "đổ dầu"),
        "TRANSPORT_OTHER" to listOf("grab", "taxi", "xe ôm", "gửi xe", "vé xe", "xe buýt", "xe bus", "vé tàu", "gojek"),
        "EDUCATION_TUITION" to listOf("học phí", "học thêm", "khóa học", "tiền học"),
        "UTILITIES_ELECTRICITY" to listOf("tiền điện", "hóa đơn điện"),
        "SHOPPING_OTHER" to listOf("quần áo", "áo", "quần", "giày", "dép", "mua sắm", "shopee", "lazada", "tiki"),
        "INCOME_SALARY" to listOf("lương", "tiền lương"),
    ).flatMap { (id, words) -> words.map { it to id } }
        .sortedByDescending { it.first.length }

    private val accentedPatterns = keywords.map { (word, id) -> Regex(VietnameseText.wordPattern(word), RegexOption.IGNORE_CASE) to id }

    // Accent-free matching is only used for text typed without accents ("ca phe"), because
    // folding accented speech would make "cá" (fish) match inside "cà phê".
    private val foldedPatterns = keywords.map { (word, id) -> Regex(VietnameseText.wordPattern(VietnameseText.fold(word))) to id }

    /** The category for [text], or null when nothing matched. */
    fun match(text: String): String? {
        val normalized = VietnameseText.nfc(text)
        accentedPatterns.firstOrNull { it.first.containsMatchIn(normalized) }?.let { return it.second }
        if (VietnameseText.hasToneMarks(normalized)) return null
        val folded = VietnameseText.fold(normalized)
        return foldedPatterns.firstOrNull { it.first.containsMatchIn(folded) }?.second
    }

    fun isKnown(id: String): Boolean = CategorySeed.find(id) != null
}
