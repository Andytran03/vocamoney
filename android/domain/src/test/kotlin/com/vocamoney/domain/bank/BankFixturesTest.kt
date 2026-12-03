package com.vocamoney.domain.bank

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.OffsetDateTime
import java.time.ZoneId

/** Runs fixtures/bank_notifications_mock.json: TC-17, TC-18, TC-25, TC-26, BNK-02…05, BR-11. */
class BankFixturesTest {
    private val root: JsonObject by lazy {
        val dir = System.getProperty("vocamoney.fixturesDir") ?: "../../fixtures"
        Json.parseToJsonElement(File(dir, "bank_notifications_mock.json").readText()).jsonObject
    }
    private val zone by lazy { ZoneId.of(root["zone"]!!.jsonPrimitive.content) }
    private val adapters by lazy { listOf<BankNotificationAdapter>(MockBankAdapter(zone)) }

    private fun millis(iso: String) = OffsetDateTime.parse(iso).toInstant().toEpochMilli()

    @Test fun everyFixtureParsesAsExpected() {
        val items = root["notifications"]!!.jsonArray.map { it.jsonObject }
        val fingerprints = mutableMapOf<String, String>()
        val failures = mutableListOf<String>()
        for (f in items) {
            val id = f["id"]!!.jsonPrimitive.content
            val posted = millis(f["posted"]!!.jsonPrimitive.content)
            val raw = RawBankNotification(f["package"]!!.jsonPrimitive.content, null, f["text"]!!.jsonPrimitive.content, posted)
            val parsed = BankIngest.route(raw, adapters, setOf(MockBankAdapter.SOURCE_ID))
            val expect = f["expect"]!!.jsonObject
            fun fail(msg: String) = failures.add("$id: $msg (got $parsed)")
            when (expect["result"]!!.jsonPrimitive.content) {
                "ignored" -> {
                    val reason = IgnoreReason.valueOf(expect["reason"]!!.jsonPrimitive.content)
                    if (parsed != BankParse.Ignored(reason)) fail("expected ignored $reason")
                }
                "tx" -> {
                    if (parsed !is BankParse.Transaction) { fail("expected a transaction"); continue }
                    fingerprints[id] = BankIngest.fingerprint(parsed, posted)
                    expect["direction"]?.let { if (parsed.direction.name != it.jsonPrimitive.content) fail("direction") }
                    expect["amount"]?.let { if (parsed.amountDong != (if (it is JsonNull) null else it.jsonPrimitive.long)) fail("amount") }
                    expect["occurred"]?.let { if (parsed.occurredAtUtc != (if (it is JsonNull) null else millis(it.jsonPrimitive.content))) fail("occurred") }
                    expect["counterparty"]?.let { if (parsed.counterparty != it.jsonPrimitive.content) fail("counterparty") }
                    expect["reference"]?.let { if (parsed.reference != it.jsonPrimitive.content) fail("reference") }
                    expect["complete"]?.let { if (parsed.complete != it.jsonPrimitive.boolean) fail("complete") }
                    expect["counterpartyHasNo"]?.jsonArray?.forEach { bad ->
                        if (parsed.counterparty.orEmpty().contains(bad.jsonPrimitive.content)) fail("counterparty keeps ${bad.jsonPrimitive.content}")
                    }
                    expect["sameAs"]?.let { if (fingerprints[id] != fingerprints[it.jsonPrimitive.content]) fail("should dedupe with $it") }
                    expect["differentFrom"]?.let { if (fingerprints[id] == fingerprints[it.jsonPrimitive.content]) fail("must not dedupe with $it") }
                }
            }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun aSourceTurnedOffReadsNothing() {
        val raw = RawBankNotification(MockBankAdapter.PACKAGE, null, "TK x1234 -85.000 VND luc 12:30 03/12/2026.", 0)
        assertEquals(BankParse.Ignored(IgnoreReason.SOURCE_OFF), BankIngest.route(raw, adapters, emptySet()))
    }

    @Test fun tooLongTextIsDropped() {
        val raw = RawBankNotification(MockBankAdapter.PACKAGE, null, "TK -85.000 VND " + "x".repeat(2_000), 0)
        assertEquals(BankParse.Ignored(IgnoreReason.TOO_LONG), BankIngest.route(raw, adapters, setOf("mock")))
    }

    @Test fun repostedNotificationHasTheSameKey() {
        val a = RawBankNotification(MockBankAdapter.PACKAGE, null, "x", 10)
        assertEquals(BankIngest.notificationKey(a), BankIngest.notificationKey(a.copy()))
        assertNotEquals(BankIngest.notificationKey(a), BankIngest.notificationKey(a.copy(postedAtUtc = 11)))
    }
}
