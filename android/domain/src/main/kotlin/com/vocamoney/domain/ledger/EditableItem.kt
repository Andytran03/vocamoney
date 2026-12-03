package com.vocamoney.domain.ledger

import com.vocamoney.domain.model.AmountVnd
import com.vocamoney.domain.model.CategorySeed
import com.vocamoney.domain.model.CategoryType
import com.vocamoney.domain.model.EntryType
import com.vocamoney.domain.model.PaymentMethod
import com.vocamoney.domain.parser.AmountExtractor
import com.vocamoney.domain.parser.CategoryMatcher
import com.vocamoney.domain.parser.DraftItem
import com.vocamoney.domain.parser.RuleBasedIntentParser

/**
 * One row of the preview while the user edits it (VOI-08). The amount stays as typed text so
 * a half-typed value is never silently rounded; it only counts once it parses to a valid VND amount.
 */
data class EditableItem(
    val description: String,
    val amountText: String,
    val categoryId: String,
    val type: EntryType,
    val paymentMethod: PaymentMethod,
) {
    val amount: AmountVnd? get() = AmountExtractor.parseField(amountText)?.let { AmountVnd.of(it) }

    val descriptionError: Boolean
        get() = description.isBlank() || description.length > RuleBasedIntentParser.MAX_DESCRIPTION_CHARS

    val categoryError: Boolean get() = categoryOptions(type).none { it == categoryId }

    val isValid: Boolean get() = amount != null && !descriptionError && !categoryError

    companion object {
        fun from(item: DraftItem) = EditableItem(
            description = item.description,
            amountText = item.amount.dong.toString(),
            categoryId = item.categoryId,
            type = item.type,
            paymentMethod = item.paymentMethod,
        )

        /** A row the user fills in: no amount yet, category guessed from the words if possible. */
        fun blank(type: EntryType, description: String): EditableItem {
            val matched = CategoryMatcher.match(description)?.takeIf { it in categoryOptions(type) }
            return EditableItem(description, "", matched ?: CategorySeed.UNCATEGORIZED, type, PaymentMethod.UNKNOWN)
        }

        /** Categories that fit an entry type, in seed order. "Chưa phân loại" fits both. */
        fun categoryOptions(type: EntryType): List<String> = CategorySeed.all
            .filter {
                when (type) {
                    EntryType.INCOME -> it.type != CategoryType.EXPENSE
                    else -> it.type != CategoryType.INCOME
                }
            }
            .map { it.id }
    }
}

object DraftTotals {
    /** Sum of the valid rows, or null while any row is invalid, so the preview never shows a wrong total. */
    fun total(items: List<EditableItem>): Long? =
        if (items.isEmpty() || items.any { !it.isValid }) null else items.sumOf { it.amount!!.dong }

    fun canSave(items: List<EditableItem>): Boolean = total(items) != null && items.size <= RuleBasedIntentParser.MAX_ITEMS
}
