package com.vocamoney.feature.voice

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vocamoney.data.bank.BankRepository
import com.vocamoney.data.bank.BankSourcePrefs
import com.vocamoney.data.bank.IngestOutcome
import com.vocamoney.data.ledger.LedgerRepository
import com.vocamoney.data.local.SeedCallback
import com.vocamoney.data.local.VocaMoneyDatabase
import com.vocamoney.domain.bank.AllocationCheck
import com.vocamoney.domain.bank.BankTxStatus
import com.vocamoney.domain.bank.MockBankAdapter
import com.vocamoney.domain.bank.RawBankNotification
import com.vocamoney.domain.parser.RuleBasedIntentParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

/** L8: voice + bank (UF-03, BNK-06, BNK-07, BR-05, BR-07). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class BankVoiceViewModelTest {
    private lateinit var db: VocaMoneyDatabase
    private lateinit var ledger: LedgerRepository
    private lateinit var bank: BankRepository
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private val now = LocalDate.of(2026, 12, 3).atTime(13, 0).atZone(zone).toInstant().toEpochMilli()

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, VocaMoneyDatabase::class.java).addCallback(SeedCallback).build()
        ledger = LedgerRepository(db, clock = { now })
        val prefs = object : BankSourcePrefs {
            override val enabledSources = setOf(MockBankAdapter.SOURCE_ID)
        }
        bank = BankRepository(db, ledger, listOf(MockBankAdapter(zone)), prefs, clock = { now })
    }

    @After fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    private fun <T> await(block: suspend () -> T): T = runBlocking { withTimeout(10_000) { block() } }

    private fun payment(amount: String, time: String, ref: String): String = await {
        val text = "TK x1234 -$amount VND luc $time 03/12/2026. ND: THANH TOAN QR. Ma GD $ref"
        (bank.ingest(RawBankNotification(MockBankAdapter.PACKAGE, null, text, now)) as IngestOutcome.New).id
    }

    private fun vm(txId: String? = null) =
        VoiceViewModel(RuleBasedIntentParser(), ledger, null, clock = { now }, bank = bank, bankTxId = txId)

    // UF-03: "Tiền ăn trưa" for a known 85k payment; the amount comes from the bank.
    @Test fun inboxSentenceWithoutAmountUsesTheBankAmount() {
        val id = payment("85.000", "12:30", "MB1")
        val vm = vm(id)
        vm.onTypedSubmit("Tiền ăn trưa")
        val preview = await { vm.state.first { it is VoiceUiState.Preview } } as VoiceUiState.Preview
        assertEquals(85_000L, preview.total)
        assertEquals("FOOD_LUNCH", preview.items.single().categoryId)
        assertEquals(id, preview.bank!!.transactionId)
        vm.onSave()
        await { vm.state.first { it is VoiceUiState.Saved } }
        assertEquals(BankTxStatus.LINKED, await { bank.get(id) }!!.status)
        assertEquals(85_000L, await { ledger.observeHistory().first() }.single().amountDong)
    }

    // BNK-07, TC-08: the spoken amount differs; the bank amount is used and the conflict shown.
    @Test fun spokenAmountConflictKeepsTheBankAmount() {
        val id = payment("85.000", "12:30", "MB1")
        val vm = vm(id)
        vm.onTypedSubmit("ăn trưa 90 nghìn")
        val preview = await { vm.state.first { it is VoiceUiState.Preview } } as VoiceUiState.Preview
        assertEquals(85_000L, preview.total)
        assertEquals(90_000L, preview.bank!!.spokenDong)
    }

    // BR-05: a split that leaves money unallocated needs an explicit OK.
    @Test fun splitWithRemainderNeedsConsent() {
        val id = payment("150.000", "12:30", "MB1")
        val vm = vm(id)
        vm.onTypedSubmit("cà phê 30k và cơm trưa 90k")
        val preview = await { vm.state.first { it is VoiceUiState.Preview } } as VoiceUiState.Preview
        assertEquals(AllocationCheck.Unallocated(30_000), preview.allocation)
        assertFalse(preview.canSave)
        vm.onAcceptRemainder(true)
        assertTrue((vm.state.value as VoiceUiState.Preview).canSave)
    }

    // PRD fixture: "85 nghìn vừa chuyển khoản là ăn trưa" with one matching payment.
    @Test fun linkSentenceFindsTheOnePayment() {
        val id = payment("85.000", "12:30", "MB1")
        payment("40.000", "12:40", "MB2")
        val vm = vm()
        vm.onTypedSubmit("85 nghìn vừa chuyển khoản là ăn trưa")
        val preview = await { vm.state.first { it is VoiceUiState.Preview } } as VoiceUiState.Preview
        assertEquals(id, preview.bank!!.transactionId)
        assertEquals("FOOD_LUNCH", preview.items.single().categoryId)
    }

    // BR-07, TC-14: two payments fit; the user must choose.
    @Test fun twoCandidatesAskTheUser() {
        payment("85.000", "12:30", "MB1")
        val later = payment("85.000", "12:50", "MB2")
        val vm = vm()
        vm.onTypedSubmit("85 nghìn vừa chuyển khoản là ăn trưa")
        val choose = await { vm.state.first { it is VoiceUiState.BankChoose } } as VoiceUiState.BankChoose
        assertEquals(later, choose.candidates.first().id)
        vm.onBankChoice(later)
        val preview = await { vm.state.first { it is VoiceUiState.Preview } } as VoiceUiState.Preview
        assertEquals(later, preview.bank!!.transactionId)
    }

    // No payment of that amount: nothing is linked; the user may save a normal entry.
    @Test fun noMatchLinksNothing() {
        payment("40.000", "12:30", "MB1")
        val vm = vm()
        vm.onTypedSubmit("85 nghìn vừa chuyển khoản là ăn trưa")
        await { vm.state.first { it is VoiceUiState.BankNoMatch } }
        vm.onSaveWithoutBank()
        val preview = vm.state.value as VoiceUiState.Preview
        assertNull(preview.bank)
        assertEquals(85_000L, preview.total)
    }
}
