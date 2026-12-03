package com.vocamoney.feature.grow

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vocamoney.data.local.SeedCallback
import com.vocamoney.data.local.VocaMoneyDatabase
import com.vocamoney.data.saving.SavingRepository
import com.vocamoney.domain.saving.GoalDraft
import com.vocamoney.domain.saving.SavingEntryKind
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

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class GoalViewModelsTest {
    private lateinit var db: VocaMoneyDatabase
    private lateinit var repository: SavingRepository

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, VocaMoneyDatabase::class.java).addCallback(SeedCallback).build()
        repository = SavingRepository(db, ZoneId.of("Asia/Ho_Chi_Minh"))
    }

    @After fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    private fun <T> await(block: suspend () -> T): T = runBlocking { withTimeout(10_000) { block() } }

    // AC01 (manual half) + AC02: nothing is written until the form is valid and confirmed.
    @Test fun createGoalValidatesThenSaves() {
        val vm = GoalEditViewModel(repository, null)
        await { vm.state.first { !it.loading } }
        vm.onChange(GoalDraft("Đi Nhật", "0", null))
        assertFalse(vm.state.value.canSave)
        vm.onSave()
        assertNull(vm.state.value.savedId)
        vm.onChange(GoalDraft("Đi Nhật", "20tr", null))
        vm.onDeadlineMonths(6)
        assertTrue(vm.state.value.canSave)
        vm.onSave()
        val saved = await { vm.state.first { it.savedId != null } }
        val goal = await { repository.observeGoals().first() }.single().goal
        assertEquals(saved.savedId, goal.id)
        assertEquals(20_000_000L, goal.targetDong)
        assertEquals(saved.today.plusMonths(6), goal.deadline)
    }

    // AND-06: a double tap writes once, and a sheet restored after process death keeps its key.
    @Test fun confirmTwiceWritesOnceAndKeyIsRestored() {
        val goalId = await { repository.createGoal(com.vocamoney.domain.saving.GoalRules.validate(GoalDraft("Quỹ", "1tr", null), repository.today())!!) }
        val handle = SavedStateHandle()
        val vm = GoalDetailViewModel(repository, goalId, handle, newKey = { "key-1" })
        await { vm.state.first { !it.loading } }
        vm.openSheet(SavingEntryKind.ALLOCATE)
        vm.onSheetChange(vm.state.value.sheet!!.copy(amountText = "200k"))

        // Process death: a new ViewModel built from the same saved state.
        val restored = GoalDetailViewModel(repository, goalId, handle, newKey = { "key-2" })
        await { restored.state.first { !it.loading } }
        val sheet = restored.state.value.sheet!!
        assertEquals("key-1", sheet.operationKey)
        assertEquals(200_000L, sheet.amountDong)

        restored.onConfirmMove()
        restored.onConfirmMove()
        vm.onConfirmMove()
        await { restored.state.first { it.sheet == null } }
        await { vm.state.first { it.sheet == null } }
        assertEquals(1, await { db.savingDao().allEntries() }.size)
        assertEquals(200_000L, await { repository.netOf(goalId) })
    }
}
