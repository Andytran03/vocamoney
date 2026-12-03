package com.vocamoney.core.designsystem

import com.vocamoney.domain.model.AmountVnd
import com.vocamoney.domain.model.CategorySeed

/** Duotone icon for each system category (PRD §8 IDs). Unknown IDs get the generic category icon. */
fun categoryGlyph(categoryId: String?): DuoGlyph = when (categoryId) {
    "FOOD_BREAKFAST" -> DuoGlyph.BREAKFAST
    "FOOD_COFFEE" -> DuoGlyph.COFFEE
    "FOOD_LUNCH" -> DuoGlyph.LUNCH
    "FOOD_GROCERIES" -> DuoGlyph.GROCERIES
    "TRANSPORT_FUEL" -> DuoGlyph.FUEL
    "TRANSPORT_OTHER" -> DuoGlyph.TRANSPORT
    "EDUCATION_TUITION" -> DuoGlyph.EDUCATION
    "UTILITIES_ELECTRICITY" -> DuoGlyph.ELECTRICITY
    "SHOPPING_OTHER" -> DuoGlyph.SHOPPING
    "INCOME_SALARY" -> DuoGlyph.SALARY
    else -> DuoGlyph.CATEGORY
}

/** Vietnamese label for a category ID; the two "Khác" categories get their group name. */
fun categoryLabel(categoryId: String?): String {
    val category = categoryId?.let { CategorySeed.find(it) } ?: return "Chưa phân loại"
    return if (category.nameVi == "Khác") "${category.parentNameVi} khác" else category.nameVi
}

/** "35.000 ₫"; zero shows as "0 ₫". */
fun formatVnd(dong: Long): String = AmountVnd.of(dong)?.format() ?: "0 ₫"
