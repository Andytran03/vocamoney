package com.vocamoney.domain.saving

import com.vocamoney.domain.parser.ParseResult
import com.vocamoney.domain.parser.RuleBasedIntentParser
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

/**
 * Runs fixtures/saving_utterances_vi.json (spec v2.1 §9, AND-05). Kept apart from the expense
 * fixtures, so U01–U17 and their test stay untouched.
 */
class SavingFixturesTest {
    private val root: JsonObject by lazy {
        val dir = System.getProperty("vocamoney.fixturesDir") ?: "../../fixtures"
        Json.parseToJsonElement(File(dir, "saving_utterances_vi.json").readText()).jsonObject
    }

    private fun goals(array: JsonArray) = array.map {
        val o = it.jsonObject
        GoalRef(o["id"]!!.jsonPrimitive.content, o["name"]!!.jsonPrimitive.content, GoalLifecycle.ACTIVE)
    }

    @Test fun everyFixtureParsesAsExpected() {
        val today = LocalDate.parse(root["today"]!!.jsonPrimitive.content)
        val defaultGoals = goals(root["goals"]!!.jsonArray)
        val failures = root["utterances"]!!.jsonArray.map { it.jsonObject }.mapNotNull { fixture ->
            val id = fixture["id"]!!.jsonPrimitive.content
            val transcript = fixture["transcript"]!!.jsonPrimitive.content
            val goals = fixture["goals"]?.jsonArray?.let(::goals) ?: defaultGoals
            val actual = SavingIntentParser.parse(transcript, goals, today)
            runCatching { check(fixture["expected"]!!.jsonObject, actual) }.exceptionOrNull()
                ?.let { "$id \"$transcript\": ${it.message} (got $actual)" }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    private fun check(expected: JsonObject, actual: SavingIntent?) {
        when (val intent = expected["intent"]!!.jsonPrimitive.content) {
            "NOT_SAVING" -> assertNull(actual)
            "CREATE_GOAL" -> {
                require(actual is SavingIntent.CreateGoal) { "expected CREATE_GOAL" }
                assertEquals(expected["name"]!!.jsonPrimitive.content, actual.name)
                assertEquals(expected["amount_vnd"]!!.jsonPrimitive.long, actual.target.dong)
                assertEquals(expected["deadline"]?.jsonPrimitive?.content, actual.deadline?.toString())
            }
            "CREATE_ALLOCATION", "CREATE_RELEASE" -> {
                require(actual is SavingIntent.Move) { "expected a move" }
                val kind = if (intent == "CREATE_ALLOCATION") SavingEntryKind.ALLOCATE else SavingEntryKind.RELEASE
                assertEquals(kind, actual.kind)
                assertEquals(expected["amount_vnd"]!!.jsonPrimitive.long, actual.amount.dong)
                assertEquals(expected["goal_ids"]!!.jsonArray.map { it.jsonPrimitive.content }, actual.matches.map { it.id })
            }
            "CLARIFICATION" -> {
                require(actual is SavingIntent.Clarify) { "expected a clarification" }
                assertEquals(expected["reason"]!!.jsonPrimitive.content, actual.reason.name)
            }
            else -> {
                require(actual is SavingIntent.Navigate) { "expected navigation" }
                assertEquals(intent, actual.target.name)
            }
        }
    }

    /** Spec §5: the expense fixtures never turn into a saving intent. */
    @Test fun expenseFixturesAreNotSaving() {
        val dir = System.getProperty("vocamoney.fixturesDir") ?: "../../fixtures"
        val utterances = Json.parseToJsonElement(File(dir, "utterances_vi.json").readText()).jsonObject["utterances"]!!.jsonArray
        val today = LocalDate.of(2026, 12, 3)
        val caught = utterances.map { it.jsonObject["transcript"]!!.jsonPrimitive.content }
            .filter { SavingIntentParser.parse(it, emptyList(), today) != null }
        assertTrue("caught by the saving parser: $caught", caught.isEmpty())
        // And the expense parser still reads S05 as before.
        assertTrue(RuleBasedIntentParser().parseNow("Mua cà phê 35k", com.vocamoney.domain.parser.ParseContext(nowUtcMillis = 0)) is ParseResult.Draft)
    }

    @Test fun sixMonthsFromTheEndOfAugustIsTheEndOfFebruary() {
        val intent = SavingIntentParser.parse("Tạo quỹ xe 10 triệu trong 6 tháng", emptyList(), LocalDate.of(2027, 8, 31)) as SavingIntent.CreateGoal
        assertEquals(LocalDate.of(2028, 2, 29), intent.deadline)
    }

    @Test fun archivedGoalsAreNotMatched() {
        val goals = listOf(GoalRef("a", "Du lịch", GoalLifecycle.ARCHIVED), GoalRef("b", "Du lịch Huế", GoalLifecycle.ACTIVE))
        assertEquals(listOf("b"), SavingIntentParser.matchGoals("du lich", goals).map { it.id })
        assertEquals(listOf("b"), SavingIntentParser.matchGoals("Quỹ du lịch Huế", goals).map { it.id })
    }
}
