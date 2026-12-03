package com.vocamoney.feature.voice

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vocamoney.data.ledger.LedgerRepository
import com.vocamoney.data.local.SeedCallback
import com.vocamoney.data.local.VocaMoneyDatabase
import com.vocamoney.domain.model.EntrySource
import com.vocamoney.domain.parser.ClarificationReason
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Mock ASR → parser → draft → ledger, end to end on an in-memory database (PRD §14 integration). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class VoiceViewModelTest {
    private lateinit var db: VocaMoneyDatabase
    private lateinit var repository: LedgerRepository

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, VocaMoneyDatabase::class.java)
            .addCallback(SeedCallback)
            .build()
        repository = LedgerRepository(db)
    }

    @After fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    private fun viewModel(speech: SpeechInput? = null) =
        VoiceViewModel(RuleBasedIntentParser(), repository, speech, clock = { NOW })

    private fun <T> await(block: suspend () -> T): T = runBlocking { withTimeout(10_000) { block() } }

    @Test fun typedCoffeeIsPreviewedThenSaved() {
        val vm = viewModel()
        vm.onTypedSubmit("Mua cà phê 35k")
        val preview = await { vm.state.first { it is VoiceUiState.Preview } } as VoiceUiState.Preview
        assertEquals(35_000L, preview.total)
        assertEquals("FOOD_COFFEE", preview.items.single().categoryId)
        assertEquals(EntrySource.MANUAL, preview.origin.source)
        assertTrue("nothing is written before Lưu", await { repository.observeHistory().first() }.isEmpty())

        vm.onSave()
        val saved = await { vm.state.first { it is VoiceUiState.Saved } } as VoiceUiState.Saved
        assertEquals(35_000L, saved.totalDong)
        assertFalse(saved.alreadySaved)
        val history = await { repository.observeHistory().first() }
        assertEquals(listOf("Cà phê"), history.map { it.description })

        vm.onRecordAnother()
        assertEquals(VoiceUiState.Idle, vm.state.value)
    }

    @Test fun undoAfterSaveRemovesTheEntries() {
        val vm = viewModel()
        vm.onTypedSubmit("Mua rau 30k và thịt 90k")
        await { vm.state.first { it is VoiceUiState.Preview } }
        vm.onSave()
        await { vm.state.first { it is VoiceUiState.Saved } }
        vm.onUndoSave()
        val undone = await { vm.state.first { it is VoiceUiState.Undone } } as VoiceUiState.Undone
        assertEquals(2, undone.count)
        assertTrue(await { repository.observeHistory().first() }.isEmpty())
    }

    @Test fun editedAmountIsWhatGetsSaved() {
        val vm = viewModel()
        vm.onTypedSubmit("Mua cà phê 35k")
        val preview = await { vm.state.first { it is VoiceUiState.Preview } } as VoiceUiState.Preview
        vm.onItemChange(0, preview.items[0].copy(amountText = "40k", description = "Cà phê sữa"))
        vm.onSave()
        await { vm.state.first { it is VoiceUiState.Saved } }
        val line = await { repository.observeHistory().first() }.single()
        assertEquals(40_000L, line.amountDong)
        assertEquals("Cà phê sữa", line.description)
    }

    @Test fun invalidAmountBlocksSave() {
        val vm = viewModel()
        vm.onTypedSubmit("Mua cà phê 35k")
        val preview = await { vm.state.first { it is VoiceUiState.Preview } } as VoiceUiState.Preview
        vm.onItemChange(0, preview.items[0].copy(amountText = "0"))
        val edited = vm.state.value as VoiceUiState.Preview
        assertFalse(edited.canSave)
        vm.onSave()
        assertTrue(vm.state.value is VoiceUiState.Preview)
    }

    @Test fun cancelWritesNothing() {
        val vm = viewModel()
        vm.onTypedSubmit("Mua rau 30k và thịt 90k")
        val preview = await { vm.state.first { it is VoiceUiState.Preview } } as VoiceUiState.Preview
        assertEquals(120_000L, preview.total)
        vm.onCancel()
        assertEquals(VoiceUiState.Idle, vm.state.value)
        assertTrue(await { repository.observeHistory().first() }.isEmpty())
    }

    @Test fun forgottenAmountBecomesARowToFill() {
        val vm = viewModel()
        vm.onTypedSubmit("Cà phê 35k và bánh mì")
        val preview = await { vm.state.first { it is VoiceUiState.Preview } } as VoiceUiState.Preview
        assertEquals(listOf("Cà phê", "Bánh mì"), preview.items.map { it.description })
        assertEquals("FOOD_BREAKFAST", preview.items[1].categoryId)
        assertFalse("the empty amount blocks saving", preview.canSave)

        vm.onItemChange(1, preview.items[1].copy(amountText = "25k"))
        assertEquals(60_000L, (vm.state.value as VoiceUiState.Preview).total)
        vm.onSave()
        await { vm.state.first { it is VoiceUiState.Saved } }
        assertEquals(2, await { repository.observeHistory().first() }.size)
    }

    @Test fun addAndRemoveRowsRecalculateTheTotal() {
        val vm = viewModel()
        vm.onTypedSubmit("Mua rau 30k và thịt 90k")
        await { vm.state.first { it is VoiceUiState.Preview } }
        vm.onAddItem()
        var preview = vm.state.value as VoiceUiState.Preview
        assertEquals(3, preview.items.size)
        assertEquals(null, preview.total)
        vm.onItemRemove(2)
        vm.onItemRemove(0)
        preview = vm.state.value as VoiceUiState.Preview
        assertEquals(90_000L, preview.total)
    }

    @Test fun missingAmountAsksInsteadOfSaving() {
        val vm = viewModel()
        vm.onTypedSubmit("Mua cà phê")
        val clarify = await { vm.state.first { it is VoiceUiState.Clarify } } as VoiceUiState.Clarify
        assertEquals(ClarificationReason.AMOUNT_MISSING, clarify.reason)
        assertTrue(await { repository.observeHistory().first() }.isEmpty())
    }

    @Test fun simulatedSpeechFlowsIntoTheSamePreview() {
        val speech = object : SpeechInput {
            override val providerName = "test-speech"
            override val isSimulated = true
            override suspend fun listen(): SpeechResult = SpeechResult.Transcript("Đổ xăng năm mươi nghìn tiền mặt")
        }
        val vm = viewModel(speech)
        assertTrue(vm.micSimulated)
        vm.onMicTap()
        val preview = await { vm.state.first { it is VoiceUiState.Preview } } as VoiceUiState.Preview
        assertEquals(EntrySource.VOICE, preview.origin.source)
        assertEquals("test-speech", preview.origin.recognizerProvider)
        assertEquals(50_000L, preview.total)
        assertEquals("TRANSPORT_FUEL", preview.items.single().categoryId)
    }

    @Test fun deniedPermissionKeepsTypingAvailable() {
        val vm = viewModel(fakeSpeech(SpeechResult.Transcript("Mua cà phê 35k")))
        vm.onPermissionDenied()
        assertEquals(VoiceUiState.PermissionDenied, vm.state.value)
        vm.onTypedSubmit("Mua cà phê 35k")
        await { vm.state.first { it is VoiceUiState.Preview } }
    }

    @Test fun recognizerErrorsAreShownNotSaved() {
        val vm = viewModel(fakeSpeech(SpeechResult.Failed(SpeechErrorCode.NO_SPEECH)))
        vm.onMicTap()
        val failed = await { vm.state.first { it is VoiceUiState.AsrFailed } } as VoiceUiState.AsrFailed
        assertEquals(SpeechErrorCode.NO_SPEECH, failed.code)

        val denied = viewModel(fakeSpeech(SpeechResult.Failed(SpeechErrorCode.PERMISSION)))
        denied.onMicTap()
        await { denied.state.first { it == VoiceUiState.PermissionDenied } }
        assertTrue(await { repository.observeHistory().first() }.isEmpty())
    }

    @Test fun simulatorIsSeparateFromTheRealMic() {
        val real = fakeSpeech(SpeechResult.Transcript("Mua cà phê 35k"), simulated = false)
        val sim = fakeSpeech(SpeechResult.Transcript("Nhận lương 15 triệu"), simulated = true)
        val vm = VoiceViewModel(RuleBasedIntentParser(), repository, real, sim, clock = { NOW })
        assertTrue(vm.simulatorAvailable)
        assertFalse(vm.micSimulated)
        vm.onSimulateTap()
        val preview = await { vm.state.first { it is VoiceUiState.Preview } } as VoiceUiState.Preview
        assertEquals("fake-true", preview.origin.recognizerProvider)
        assertEquals(15_000_000L, preview.total)
    }

    private fun fakeSpeech(result: SpeechResult, simulated: Boolean = false) = object : SpeechInput {
        override val providerName = "fake-$simulated"
        override val isSimulated = simulated
        override suspend fun listen(): SpeechResult = result
    }

    @Test fun withoutSpeechInputTheMicDoesNothing() {
        val vm = viewModel(speech = null)
        assertFalse(vm.micAvailable)
        vm.onMicTap()
        assertEquals(VoiceUiState.Idle, vm.state.value)
    }

    private companion object {
        const val NOW = 1_796_281_200_000L
    }
}
