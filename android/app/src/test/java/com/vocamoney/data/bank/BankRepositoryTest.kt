package com.vocamoney.data.bank

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vocamoney.data.ledger.BankLink
import com.vocamoney.data.ledger.BankRefusal
import com.vocamoney.data.ledger.ConfirmedItem
import com.vocamoney.data.ledger.LedgerRepository
import com.vocamoney.data.ledger.SaveOutcome
import com.vocamoney.data.ledger.SaveRequest
import com.vocamoney.data.local.SeedCallback
import com.vocamoney.data.local.VocaMoneyDatabase
import com.vocamoney.domain.bank.BankTxStatus
import com.vocamoney.domain.bank.IgnoreReason
import com.vocamoney.domain.bank.MockBankAdapter
import com.vocamoney.domain.bank.RawBankNotification
import com.vocamoney.domain.ledger.DashboardStats
import com.vocamoney.domain.model.AmountVnd
import com.vocamoney.domain.model.EntrySource
import com.vocamoney.domain.model.EntryType
import com.vocamoney.domain.model.PaymentMethod
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class BankRepositoryTest {
    private lateinit var db: VocaMoneyDatabase
    private lateinit var ledger: LedgerRepository
    private lateinit var bank: BankRepository
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private val now = java.time.LocalDate.of(2026, 12, 3).atTime(12, 31).atZone(zone).toInstant().toEpochMilli()
    private var enabled = setOf(MockBankAdapter.SOURCE_ID)
    private var ids = 0

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, VocaMoneyDatabase::class.java).addCallback(SeedCallback).build()
        ledger = LedgerRepository(db, clock = { now }, newId = { "l-${++ids}" })
        val prefs = object : BankSourcePrefs {
            override val enabledSources: Set<String> get() = enabled
        }
        bank = BankRepository(db, ledger, listOf(MockBankAdapter(zone)), prefs, clock = { now }, newId = { "b-${++ids}" })
    }

    @After fun tearDown() = db.close()

    private fun note(text: String, posted: Long = now) = RawBankNotification(MockBankAdapter.PACKAGE, null, text, posted)

    private val lunch = "TK x1234 -85.000 VND luc 12:30 03/12/2026. ND: THANH TOAN QR QUAN COM. Ma GD MB0001"

    private fun ingest(text: String = lunch, posted: Long = now) = runBlocking { (bank.ingest(note(text, posted)) as IngestOutcome.New).id }

    private fun confirmedTotal() = runBlocking { ledger.observeHistory().first() }
        .let { DashboardStats.compute(it, now, zone) }.monthExpense

    // BNK-05, TC-18: the same notification twice, or reposted later, is one transaction.
    @Test fun duplicatesAreImportedOnce() = runBlocking {
        val id = ingest()
        assertEquals(IngestOutcome.Duplicate, bank.ingest(note(lunch)))
        assertEquals(IngestOutcome.Duplicate, bank.ingest(note(lunch, now + 60_000)))
        assertEquals(listOf(id), bank.observePending().first().map { it.id })
    }

    // BNK-01, BNK-04: a source that is off reads nothing; OTPs are never stored.
    @Test fun offSourceAndOtpAreNotStored() = runBlocking {
        assertEquals(IngestOutcome.Ignored(IgnoreReason.OTP), bank.ingest(note("Ma OTP cua quy khach la 482913.")))
        enabled = emptySet()
        assertEquals(IngestOutcome.Ignored(IgnoreReason.SOURCE_OFF), bank.ingest(note(lunch)))
        assertTrue(bank.observePending().first().isEmpty())
    }

    // Reporting invariant: pending is not spending; a categorised payment counts once (TC-07).
    @Test fun categorizeCountsOnce() = runBlocking {
        val id = ingest()
        assertEquals(0L, confirmedTotal())
        assertTrue(bank.categorize(id, "FOOD_LUNCH", "Quán cơm", "k1") is SaveOutcome.Saved)
        assertTrue(bank.categorize(id, "FOOD_LUNCH", "Quán cơm", "k1") is SaveOutcome.AlreadySaved)
        assertEquals(SaveOutcome.BankRefused(BankRefusal.NOT_PENDING), bank.categorize(id, "FOOD_COFFEE", "x", "k2"))
        assertEquals(85_000L, confirmedTotal())
        assertEquals(BankTxStatus.LINKED, bank.get(id)!!.status)
        val entry = ledger.observeHistory().first().single()
        assertEquals(EntrySource.BANK, entry.source)
    }

    // BR-05: a split must add up; less needs the user's OK; more is refused and writes nothing.
    @Test fun splitReconciles() = runBlocking {
        val id = ingest("TK x1234 -120.000 VND luc 12:30 03/12/2026. ND: CAFE VA COM. Ma GD MB0002")
        fun item(amount: Long, cat: String) = ConfirmedItem(cat, AmountVnd.of(amount)!!, cat, EntryType.EXPENSE, PaymentMethod.BANK)
        fun save(key: String, items: List<ConfirmedItem>, allow: Boolean = false) =
            runBlocking { ledger.save(SaveRequest(key, "cà phê 30k cơm 100k", "typed", EntrySource.VOICE, now, items, BankLink(id, allowUnallocated = allow))) }

        assertEquals(SaveOutcome.BankRefused(BankRefusal.NOT_BALANCED), save("a", listOf(item(30_000, "FOOD_COFFEE"), item(100_000, "FOOD_LUNCH"))))
        assertEquals(SaveOutcome.BankRefused(BankRefusal.NOT_BALANCED), save("b", listOf(item(30_000, "FOOD_COFFEE"))))
        assertTrue(ledger.observeHistory().first().isEmpty())
        assertTrue(save("c", listOf(item(30_000, "FOOD_COFFEE"), item(90_000, "FOOD_LUNCH"))) is SaveOutcome.Saved)
        assertEquals(120_000L, confirmedTotal())
        assertEquals(2, db.bankDao().allocationsForTransaction(id).size)
    }

    // BR-06: an internal transfer is kept but is not spending.
    @Test fun transferIsNotSpending() = runBlocking {
        val id = ingest()
        assertTrue(bank.markTransfer(id, "t1") is SaveOutcome.Saved)
        assertEquals(BankTxStatus.TRANSFER, bank.get(id)!!.status)
        assertEquals(0L, confirmedTotal())
    }

    @Test fun ignoreAndRestore() = runBlocking {
        val id = ingest()
        assertTrue(bank.ignore(id))
        assertTrue(bank.observePending().first().isEmpty())
        assertTrue(bank.restore(id))
        assertFalse(bank.restore(id))
        assertEquals(1, bank.observePending().first().size)
    }

    // Deleting the entries puts the payment back in the inbox; undo takes it out again.
    @Test fun deleteReturnsThePaymentAndRestoreNeverDoubleCounts() = runBlocking {
        val id = ingest()
        bank.categorize(id, "FOOD_LUNCH", "Quán cơm", "k1")
        val first = ledger.observeHistory().first().single().id
        ledger.delete(listOf(first))
        assertEquals(BankTxStatus.PENDING_REVIEW, bank.get(id)!!.status)
        assertTrue(ledger.restore(listOf(first)).isNotEmpty())
        assertEquals(BankTxStatus.LINKED, bank.get(id)!!.status)

        // Deleted, then linked again elsewhere: restoring the old entry is refused.
        ledger.delete(listOf(first))
        bank.categorize(id, "FOOD_COFFEE", "Cà phê", "k2")
        assertTrue(ledger.restore(listOf(first)).isEmpty())
        assertEquals(85_000L, confirmedTotal())
    }

    // BR-14: turning the source off keeps what was confirmed; delete-all clears the bank tables.
    @Test fun sourceOffKeepsEntriesAndDeleteAllClears() = runBlocking {
        val id = ingest()
        bank.categorize(id, "FOOD_LUNCH", "Quán cơm", "k1")
        enabled = emptySet()
        assertEquals(85_000L, confirmedTotal())
        ledger.deleteAllData()
        assertEquals(null, bank.get(id))
        assertTrue(ledger.observeHistory().first().isEmpty())
    }
}
