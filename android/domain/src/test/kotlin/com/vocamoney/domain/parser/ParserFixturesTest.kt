package com.vocamoney.domain.parser

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Runs every sentence in fixtures/utterances_vi.json through the on-device parser (PRD §9, TC-01..TC-04). */
class ParserFixturesTest {
    private val parser = RuleBasedIntentParser()
    private val context = ParseContext(nowUtcMillis = NOW)

    private val fixtures: List<JsonObject> by lazy {
        val dir = System.getProperty("vocamoney.fixturesDir") ?: "../../fixtures"
        Json.parseToJsonElement(File(dir, "utterances_vi.json").readText())
            .jsonObject["utterances"]!!.jsonArray.map { it.jsonObject }
    }

    @Test fun everyFixtureParsesAsExpected() {
        val failures = fixtures.mapNotNull { fixture ->
            val id = fixture["id"]!!.jsonPrimitive.content
            val transcript = fixture["transcript"]!!.jsonPrimitive.content
            val expected = fixture["expected"]!!.jsonObject
            val actual = parser.parseNow(transcript, context)
            runCatching { check(expected, actual) }.exceptionOrNull()?.let { "$id \"$transcript\": ${it.message} (got $actual)" }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    private fun check(expected: JsonObject, actual: ParseResult) {
        when (val intent = expected["intent"]!!.jsonPrimitive.content) {
            "EXPENSE", "MULTI_EXPENSE", "INCOME" -> {
                require(actual is ParseResult.Draft) { "expected a draft" }
                assertEquals(intent, actual.intent.name)
                expected["relative_date"]?.let { assertEquals(it.jsonPrimitive.content, actual.relativeDate.name) }
                val items = expected["items"]!!.jsonArray.map { it.jsonObject }
                assertEquals("item count", items.size, actual.items.size)
                items.zip(actual.items).forEach { (want, got) ->
                    assertEquals(want["description"]!!.jsonPrimitive.content, got.description)
                    assertEquals(want["amount_vnd"]!!.jsonPrimitive.long, got.amount.dong)
                    assertEquals(want["category_id"]!!.jsonPrimitive.content, got.categoryId)
                    assertEquals(want["payment_method"]!!.jsonPrimitive.content, got.paymentMethod.name)
                }
                val missing = expected["items_missing_amount"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty()
                assertEquals("items missing an amount", missing, actual.itemsMissingAmount)
            }
            "CLARIFICATION" -> {
                require(actual is ParseResult.NeedClarification) { "expected a clarification" }
                val missing = expected["unresolved_fields"]!!.jsonArray.map { it.jsonPrimitive.content }
                assertEquals(listOf("amount_vnd"), missing)
                assertEquals(listOf(MissingField.AMOUNT), actual.missing)
            }
            "LINK_TRANSACTION" -> {
                require(actual is ParseResult.Deferred && actual.intent == DeferredIntent.LINK_TRANSACTION) { "expected a deferred link" }
                assertEquals(expected["link_amount_vnd"]!!.jsonPrimitive.long, actual.amount?.dong)
            }
            "EDIT_TRANSACTION" -> {
                require(actual is ParseResult.Deferred && actual.intent == DeferredIntent.EDIT_TRANSACTION) { "expected a deferred edit" }
                assertEquals(expected["new_amount_vnd"]!!.jsonPrimitive.long, actual.amount?.dong)
            }
            "UNKNOWN" -> require(actual == ParseResult.Unknown) { "expected unknown" }
            else -> error("fixture intent $intent has no check")
        }
    }

    private companion object {
        /** 2026-12-03 14:00 in Hà Nội. */
        const val NOW = 1_796_281_200_000L
    }
}
