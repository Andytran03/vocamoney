package com.vocamoney.data.ledger

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vocamoney.data.local.SeedCallback
import com.vocamoney.data.local.VocaMoneyDatabase
import com.vocamoney.data.local.entity.AuditAction
import com.vocamoney.domain.model.AmountVnd
import com.vocamoney.domain.model.EntrySource
import com.vocamoney.domain.model.EntryStatus
import com.vocamoney.domain.model.EntryType
import com.vocamoney.domain.model.PaymentMethod
import com.vocamoney.domain.model.VoiceSessionStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class LedgerRepositoryTest {
    private lateinit var db: VocaMoneyDatabase
    private lateinit var repository: LedgerRepository
    private var ids = 0
    private var now = NOW

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, VocaMoneyDatabase::class.java)
            .addCallback(SeedCallback)
            .allowMainThreadQueries()
            .build()
        repository = LedgerRepository(db, clock = { now }, newId = { "id-${++ids}" })
    }

    @After fun tearDown() = db.close()

    @Test fun savesSessionAndEntryAsConfirmed() = runTest {
        val outcome = repository.save(request("k1", item("Cà phê", 35_000, "FOOD_COFFEE")))

        assertTrue(outcome is SaveOutcome.Saved)
        val session = db.voiceSessionDao().findByIdempotencyKey("k1")!!
        assertEquals(VoiceSessionStatus.SAVED, session.status)
        assertEquals("Mua cà phê 35k", session.transcript)
        val entry = db.ledgerDao().getById(outcome.entryIds.single())!!
        assertEquals(35_000L, entry.amountVnd)
        assertEquals(EntryStatus.CONFIRMED, entry.status)
        assertEquals(EntrySource.VOICE, entry.source)
        assertEquals(session.id, entry.voiceSessionId)
        assertNull("a single item has no batch", entry.batchId)
    }

    @Test fun sameKeyTwiceWritesOnce() = runTest {
        val first = repository.save(request("k1", item("Cà phê", 35_000, "FOOD_COFFEE")))
        val second = repository.save(request("k1", item("Cà phê", 35_000, "FOOD_COFFEE")))

        assertTrue(second is SaveOutcome.AlreadySaved)
        assertEquals(first.entryIds, second.entryIds)
        assertEquals(1, repository.observeHistory().first().size)
    }

    @Test fun batchSharesOneBatchId() = runTest {
        val outcome = repository.save(
            request("k1", item("Rau", 30_000, "FOOD_GROCERIES"), item("Thịt", 90_000, "FOOD_GROCERIES")),
        )
        val entries = db.ledgerDao().getBySession(outcome.sessionId)
        assertEquals(2, entries.size)
        assertNotNull(entries[0].batchId)
        assertEquals(entries[0].batchId, entries[1].batchId)
        assertEquals(120_000L, entries.sumOf { it.amountVnd })
    }

    @Test fun failedItemRollsBackTheWholeBatch() = runTest {
        try {
            repository.save(request("k1", item("Rau", 30_000, "FOOD_GROCERIES"), item("Lạ", 1_000, "NOT_A_CATEGORY")))
            fail("expected a foreign key failure")
        } catch (expected: SQLiteConstraintException) {
            // LED-01: all or nothing.
        }
        assertNull(db.voiceSessionDao().findByIdempotencyKey("k1"))
        assertTrue(repository.observeHistory().first().isEmpty())

        // The same key can be saved once the draft is fixed.
        val retry = repository.save(request("k1", item("Rau", 30_000, "FOOD_GROCERIES")))
        assertTrue(retry is SaveOutcome.Saved)
    }

    @Test fun historyIsNewestFirst() = runTest {
        repository.save(request("k1", item("Cà phê", 35_000, "FOOD_COFFEE"), occurredAt = NOW - 1_000))
        repository.save(request("k2", item("Lương", 15_000_000, "INCOME_SALARY", EntryType.INCOME), occurredAt = NOW))
        val history = repository.observeHistory().first()
        assertEquals(listOf("Lương", "Cà phê"), history.map { it.description })
        assertEquals(EntryType.INCOME, history.first().type)
    }

    @Test fun editLogsWhatChanged() = runTest {
        val id = repository.save(request("k1", item("Cà phê", 35_000, "FOOD_COFFEE"))).entryIds.single()
        assertTrue(repository.update(id, item("Cà phê sữa", 40_000, "FOOD_COFFEE")))

        val entry = db.ledgerDao().getById(id)!!
        assertEquals(40_000L, entry.amountVnd)
        val events = db.auditDao().getForEntity(id)
        assertEquals(listOf(AuditAction.CREATE, AuditAction.UPDATE), events.map { it.action })
        assertTrue(events[1].summary, events[1].summary.contains("35.000 ₫ → 40.000 ₫"))
        assertTrue("the transcript never goes into the log", events.none { (it.afterJson ?: "").contains("Mua cà phê") })

        // Saving the same values again writes no extra event.
        assertTrue(repository.update(id, item("Cà phê sữa", 40_000, "FOOD_COFFEE")))
        assertEquals(2, db.auditDao().getForEntity(id).size)
    }

    @Test fun deleteHidesFromHistoryAndUndoRestores() = runTest {
        val id = repository.save(request("k1", item("Cà phê", 35_000, "FOOD_COFFEE"))).entryIds.single()
        assertEquals(listOf(id), repository.delete(listOf(id)))
        assertTrue(repository.observeHistory().first().isEmpty())
        assertEquals(listOf(id), repository.lastDeletion.value)
        assertEquals(EntryStatus.DELETED, db.ledgerDao().getById(id)!!.status)
        assertEquals(false, repository.update(id, item("x", 1_000, "FOOD_COFFEE")))

        assertEquals(listOf(id), repository.restore(listOf(id)))
        assertEquals(1, repository.observeHistory().first().size)
        assertNull(repository.lastDeletion.value)
        assertEquals(
            listOf(AuditAction.CREATE, AuditAction.DELETE, AuditAction.RESTORE),
            db.auditDao().getForEntity(id).map { it.action },
        )
        // Deleting twice does nothing the second time.
        repository.delete(listOf(id))
        assertTrue(repository.delete(listOf(id)).isEmpty())
    }

    @Test fun detailShowsSourceAndTranscript() = runTest {
        val id = repository.save(request("k1", item("Cà phê", 35_000, "FOOD_COFFEE"))).entryIds.single()
        val detail = repository.observeEntry(id).first()!!
        assertEquals("Mua cà phê 35k", detail.transcript)
        assertEquals(EntrySource.VOICE, detail.line.source)
        assertEquals(1, detail.changes.size)
    }

    @Test fun sentencesAreClearedAfterThirtyDaysButEntriesStay() = runTest {
        repository.save(request("k1", item("Cà phê", 35_000, "FOOD_COFFEE")))
        now = NOW + 29L * 86_400_000
        assertEquals(0, repository.clearExpiredTranscripts())
        now = NOW + 30L * 86_400_000
        assertEquals(1, repository.clearExpiredTranscripts())
        assertNull(db.voiceSessionDao().findByIdempotencyKey("k1")!!.transcript)
        assertEquals(1, repository.observeHistory().first().size)
    }

    @Test fun clearAllSentencesKeepsEntries() = runTest {
        repository.save(request("k1", item("Cà phê", 35_000, "FOOD_COFFEE")))
        repository.save(request("k2", item("Rau", 30_000, "FOOD_GROCERIES")))
        assertEquals(2, repository.clearAllTranscripts())
        assertEquals(2, repository.observeHistory().first().size)
    }

    @Test fun deleteAllRemovesEverythingButCategories() = runTest {
        val id = repository.save(request("k1", item("Cà phê", 35_000, "FOOD_COFFEE"))).entryIds.single()
        repository.deleteAllData()
        assertNull(db.ledgerDao().getById(id))
        assertNull(db.voiceSessionDao().findByIdempotencyKey("k1"))
        assertTrue(db.auditDao().getForEntity(id).isEmpty())
        assertEquals(11, db.categoryDao().getAll().size)
    }

    @Test fun exportHasOneRowPerConfirmedEntry() = runTest {
        repository.save(request("k1", item("Rau", 30_000, "FOOD_GROCERIES"), item("Thịt", 90_000, "FOOD_GROCERIES")))
        val deleted = repository.save(request("k2", item("Cà phê", 35_000, "FOOD_COFFEE"))).entryIds
        repository.delete(deleted)
        val export = repository.exportCsv(java.time.ZoneId.of("Asia/Ho_Chi_Minh"))
        assertEquals(2, export.count)
        assertEquals(3, export.csv.trim().lines().size)
    }

    private fun item(description: String, amount: Long, category: String, type: EntryType = EntryType.EXPENSE) =
        ConfirmedItem(description, AmountVnd.of(amount)!!, category, type, PaymentMethod.UNKNOWN)

    private fun request(key: String, vararg items: ConfirmedItem, occurredAt: Long = NOW) = SaveRequest(
        idempotencyKey = key,
        transcript = "Mua cà phê 35k",
        recognizerProvider = "simulated-debug",
        source = EntrySource.VOICE,
        occurredAtUtc = occurredAt,
        items = items.toList(),
    )

    private companion object {
        const val NOW = 1_796_281_200_000L
    }
}
