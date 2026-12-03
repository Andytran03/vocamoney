package com.vocamoney.feature.voice

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vocamoney.data.ledger.LedgerRepository
import com.vocamoney.data.local.SeedCallback
import com.vocamoney.data.local.VocaMoneyDatabase
import com.vocamoney.data.saving.SavingRepository
import com.vocamoney.domain.model.AmountVnd
import com.vocamoney.domain.model.EntrySource
import com.vocamoney.domain.parser.RuleBasedIntentParser
import com.vocamoney.domain.saving.GoalPriority
import com.vocamoney.domain.saving.SavingClarification
import com.vocamoney.domain.saving.ValidGoal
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
import java.time.ZoneId

/** S2: saving sentences through the voice screen, on an in-memory database. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class SavingVoiceTest {
    private lateinit var db: VocaMoneyDatabase
    private lateinit var ledger: LedgerRepository
    private lateinit var saving: SavingRepository

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, VocaMoneyDatabase::class.java).addCallback(SeedCallback).build()
        ledger = LedgerRepository(db)
        saving = SavingRepository(db, ZoneId.of("Asia/Ho_Chi_Minh"))
    }

    @After fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    private fun <T> await(block: suspend () -> T): T = runBlocking { withTimeout(10_000) { block() } }

    private fun viewModel() = VoiceViewModel(RuleBasedIntentParser(), ledger, null, saving = saving)

    private fun goal(name: String) = await {
        saving.createGoal(ValidGoal(name, AmountVnd.of(20_000_000)!!, null, GoalPriority.NORMAL, "WALLET"))
    }

    @Test fun allocationIsConfirmedThenWrittenOnce() {
        val id = goal("Du lịch")
        val vm = viewModel()
        vm.onTypedSubmit("Bỏ 200 nghìn vào quỹ du lịch")
        val preview = await { vm.state.first { it is VoiceUiState.SavingPreview } } as VoiceUiState.SavingPreview
        assertEquals(id, (preview.proposal as SavingProposal.Move).goalId)
        assertEquals(0L, await { saving.netOf(id) })

        vm.onSavingConfirm()
        vm.onSavingConfirm()
        val done = await { vm.state.first { it is VoiceUiState.SavingSaved } } as VoiceUiState.SavingSaved
        assertEquals(200_000L, done.amountDong)
        assertEquals(200_000L, await { saving.netOf(id) })
        assertEquals(EntrySource.VOICE, await { db.savingDao().allEntries() }.single().source)
        // AC04: no ledger row for an earmark.
        assertTrue(await { ledger.observeHistory().first() }.isEmpty())
    }

    @Test fun twoGoalsWithTheSameNameNeedAPick() {
        goal("Du lịch")
        val second = goal("Du lịch")
        val vm = viewModel()
        vm.onTypedSubmit("Bỏ 100k vào quỹ du lịch")
        val preview = await { vm.state.first { it is VoiceUiState.SavingPreview } } as VoiceUiState.SavingPreview
        val move = preview.proposal as SavingProposal.Move
        assertNull(move.goalId)
        assertFalse(preview.canSave)
        vm.onSavingChange(move.copy(goalId = second))
        assertTrue((vm.state.value as VoiceUiState.SavingPreview).canSave)
    }

    @Test fun createGoalByVoice() {
        val vm = viewModel()
        vm.onTypedSubmit("Tạo quỹ du lịch 20 triệu trong 6 tháng")
        val preview = await { vm.state.first { it is VoiceUiState.SavingPreview } } as VoiceUiState.SavingPreview
        vm.onSavingConfirm()
        await { vm.state.first { it is VoiceUiState.SavingSaved } }
        val created = await { saving.observeGoals().first() }.single().goal
        assertEquals("Du lịch", created.name)
        assertEquals(preview.today.plusMonths(6), created.deadline)
    }

    @Test fun savingWithoutGoalAsksAndExpensesStayTheSame() {
        val vm = viewModel()
        vm.onTypedSubmit("Tiết kiệm 200 nghìn")
        val clarify = await { vm.state.first { it is VoiceUiState.SavingClarify } } as VoiceUiState.SavingClarify
        assertEquals(SavingClarification.GOAL_MISSING, clarify.reason)
        vm.onTypedSubmit("Mua cà phê 35k")
        await { vm.state.first { it is VoiceUiState.Preview } }
    }
}
