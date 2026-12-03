package com.vocamoney.feature.history

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vocamoney.data.ledger.ConfirmedItem
import com.vocamoney.data.ledger.LedgerRepository
import com.vocamoney.data.ledger.SaveRequest
import com.vocamoney.data.local.SeedCallback
import com.vocamoney.data.local.VocaMoneyDatabase
import com.vocamoney.domain.model.AmountVnd
import com.vocamoney.domain.model.EntrySource
import com.vocamoney.domain.model.EntryType
import com.vocamoney.domain.model.PaymentMethod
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class EntryDetailViewModelTest {
    private lateinit var db: VocaMoneyDatabase
    private lateinit var repository: LedgerRepository
    private lateinit var entryId: String

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, VocaMoneyDatabase::class.java).addCallback(SeedCallback).build()
        repository = LedgerRepository(db)
        entryId = await {
            repository.save(
                SaveRequest(
                    "k1", "Mua cà phê 35k", "typed", EntrySource.MANUAL, 1_000L,
                    listOf(ConfirmedItem("Cà phê", AmountVnd.of(35_000)!!, "FOOD_COFFEE", EntryType.EXPENSE, PaymentMethod.UNKNOWN)),
                ),
            ).entryIds.single()
        }
    }

    @After fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    private fun <T> await(block: suspend () -> T): T = runBlocking { withTimeout(10_000) { block() } }

    @Test fun editThenSaveUpdatesTheLedger() {
        val vm = EntryDetailViewModel(entryId, repository)
        val loaded = await { vm.state.first { it.edit != null } }
        assertFalse("nothing changed yet", loaded.canSave)

        vm.onChange(loaded.edit!!.copy(amountText = "40k"))
        assertTrue(vm.state.value.canSave)
        vm.onSave()
        await { vm.state.first { it.savedMessage } }
        assertEquals(40_000L, await { repository.observeHistory().first() }.single().amountDong)
        val settled = await { vm.state.first { it.detail?.changes?.size == 2 } }
        assertFalse(settled.changed)
    }

    @Test fun deleteMarksDeleted() {
        val vm = EntryDetailViewModel(entryId, repository)
        await { vm.state.first { it.edit != null } }
        vm.onDelete()
        await { vm.state.first { it.deleted } }
        assertTrue(await { repository.observeHistory().first() }.isEmpty())
    }
}
