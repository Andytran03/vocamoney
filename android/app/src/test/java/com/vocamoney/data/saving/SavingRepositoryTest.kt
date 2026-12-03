package com.vocamoney.data.saving

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vocamoney.data.ledger.LedgerRepository
import com.vocamoney.data.local.SeedCallback
import com.vocamoney.data.local.VocaMoneyDatabase
import com.vocamoney.domain.model.AmountVnd
import com.vocamoney.domain.saving.GoalLifecycle
import com.vocamoney.domain.saving.GoalPriority
import com.vocamoney.domain.saving.SavingEntryKind
import com.vocamoney.domain.saving.SavingRejection
import com.vocamoney.domain.saving.ValidGoal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class SavingRepositoryTest {
    private lateinit var db: VocaMoneyDatabase
    private lateinit var repository: SavingRepository
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")

    // 03/12/2026 10:00 in Hà Nội.
    private val now = LocalDate.of(2026, 12, 3).atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
    private val today = LocalDate.of(2026, 12, 3)
    private var ids = 0

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, VocaMoneyDatabase::class.java)
            .addCallback(SeedCallback)
            .build()
        repository = SavingRepository(db, zone, clock = { now }, newId = { "id-${++ids}" })
    }

    @After fun tearDown() = db.close()

    private fun goal(target: Long = 1_000_000, name: String = "Du lịch") =
        ValidGoal(name, AmountVnd.of(target)!!, today.plusMonths(6), GoalPriority.NORMAL, "WALLET")

    private fun move(key: String, goalId: String, amount: Long, kind: SavingEntryKind = SavingEntryKind.ALLOCATE, date: LocalDate = today) =
        MoveRequest(key, goalId, kind, amount, date, null)

    // AC03 + AC04: the net moves, the ledger does not.
    @Test fun allocateAndReleaseNeverTouchTheLedger() = runBlocking {
        val id = repository.createGoal(goal())
        assertTrue(repository.allocate(move("k1", id, 100_000)) is MoveOutcome.Done)
        assertTrue(repository.release(move("k2", id, 40_000)) is MoveOutcome.Done)
        assertEquals(60_000L, repository.netOf(id))
        val summary = repository.observeGoals().first().single()
        assertEquals(60_000L, summary.netDong)
        assertEquals(6, SavingRepository.progress(summary, today).percent)
        assertTrue(LedgerRepository(db).observeHistory().first().isEmpty())
    }

    // AC06: a retry with the same key writes once; a different payload is a conflict.
    @Test fun operationKeyIsIdempotent() = runBlocking {
        val id = repository.createGoal(goal())
        val first = repository.allocate(move("k1", id, 100_000)) as MoveOutcome.Done
        assertEquals(MoveOutcome.AlreadyDone(first.entryId), repository.allocate(move("k1", id, 100_000)))
        assertEquals(MoveOutcome.Conflict, repository.allocate(move("k1", id, 200_000)))
        assertEquals(100_000L, repository.netOf(id))
    }

    // AC05: two releases of 300k from 500k, at the same time: exactly one succeeds.
    @Test fun concurrentReleasesNeverGoNegative() = runBlocking {
        val id = repository.createGoal(goal())
        repository.allocate(move("k0", id, 500_000))
        val outcomes = listOf("a", "b").map { key ->
            async(Dispatchers.IO) { repository.release(move(key, id, 300_000, SavingEntryKind.RELEASE)) }
        }.awaitAll()
        assertEquals(1, outcomes.count { it is MoveOutcome.Done })
        assertEquals(1, outcomes.count { it == MoveOutcome.Rejected(SavingRejection.EXCEEDS_NET) })
        assertEquals(200_000L, repository.netOf(id))
    }

    // AC07.
    @Test fun releaseMoreThanNetAndArchiveWithMoneyAreRejected() = runBlocking {
        val id = repository.createGoal(goal())
        repository.allocate(move("k0", id, 50_000))
        assertEquals(MoveOutcome.Rejected(SavingRejection.EXCEEDS_NET), repository.release(move("k1", id, 50_001, SavingEntryKind.RELEASE)))
        assertEquals(SavingRejection.ARCHIVE_NEEDS_ZERO_NET, repository.archive(id))
        repository.release(move("k2", id, 50_000, SavingEntryKind.RELEASE))
        assertNull(repository.archive(id))
        assertEquals(GoalLifecycle.ARCHIVED, repository.observeGoal(id).first()!!.lifecycle)
        assertEquals(MoveOutcome.Rejected(SavingRejection.GOAL_ARCHIVED), repository.allocate(move("k3", id, 1)))
    }

    @Test fun pausedGoalBlocksAllocationButNotRelease() = runBlocking {
        val id = repository.createGoal(goal())
        repository.allocate(move("k0", id, 50_000))
        assertTrue(repository.pause(id))
        assertEquals(MoveOutcome.Rejected(SavingRejection.GOAL_PAUSED), repository.allocate(move("k1", id, 1)))
        assertTrue(repository.release(move("k2", id, 10_000, SavingEntryKind.RELEASE)) is MoveOutcome.Done)
        assertTrue(repository.resume(id))
        assertTrue(repository.allocate(move("k3", id, 1)) is MoveOutcome.Done)
    }

    @Test fun futureDateIsRejected() = runBlocking {
        val id = repository.createGoal(goal())
        assertEquals(MoveOutcome.Rejected(SavingRejection.DATE_IN_FUTURE), repository.allocate(move("k", id, 1, date = today.plusDays(1))))
    }

    // AC10 (the saving half): a reversal is a compensating entry on the original date, once only.
    @Test fun reversalCompensatesOnce() = runBlocking {
        val id = repository.createGoal(goal())
        val original = (repository.allocate(move("k0", id, 30_000, date = today.minusDays(2))) as MoveOutcome.Done).entryId
        val reversal = repository.reverse(original, "r1") as MoveOutcome.Done
        assertEquals(0L, repository.netOf(id))
        val entries = repository.observeEntries(id).first()
        assertEquals(2, entries.size)
        val row = entries.single { it.id == reversal.entryId }
        assertEquals(SavingEntryKind.RELEASE, row.kind)
        assertEquals(original, row.reversalOf)
        assertEquals(today.minusDays(2), row.effectiveLocal)
        assertEquals(MoveOutcome.AlreadyDone(reversal.entryId), repository.reverse(original, "r1"))
        assertEquals(MoveOutcome.Rejected(SavingRejection.ALREADY_REVERSED), repository.reverse(original, "r2"))
        assertEquals(MoveOutcome.Rejected(SavingRejection.NOT_REVERSIBLE), repository.reverse(reversal.entryId, "r3"))
    }

    @Test fun reversalCannotMakeNetNegative() = runBlocking {
        val id = repository.createGoal(goal())
        val original = (repository.allocate(move("k0", id, 30_000)) as MoveOutcome.Done).entryId
        repository.release(move("k1", id, 20_000, SavingEntryKind.RELEASE))
        assertEquals(MoveOutcome.Rejected(SavingRejection.EXCEEDS_NET), repository.reverse(original, "r1"))
    }

    // AC20: unknown IDs write nothing.
    @Test fun unknownIdsAreRejected() = runBlocking {
        assertEquals(MoveOutcome.Rejected(SavingRejection.GOAL_NOT_FOUND), repository.allocate(move("k", "nope", 1)))
        assertEquals(MoveOutcome.Rejected(SavingRejection.ENTRY_NOT_FOUND), repository.reverse("nope", "r"))
        assertEquals(SavingRejection.GOAL_NOT_FOUND, repository.delete("nope"))
        assertTrue(db.savingDao().allEntries().isEmpty())
    }

    @Test fun goalWithEntriesIsNeverDeleted() = runBlocking {
        val keep = repository.createGoal(goal())
        repository.allocate(move("k", keep, 1))
        assertEquals(SavingRejection.DELETE_HAS_ENTRIES, repository.delete(keep))
        val empty = repository.createGoal(goal(name = "Trống"))
        assertNull(repository.delete(empty))
        assertEquals(listOf(keep), repository.observeGoals().first().map { it.goal.id })
    }

    // AC08: editing the target changes "reached" without touching entries.
    @Test fun editKeepsEntries() = runBlocking {
        val id = repository.createGoal(goal(target = 100_000))
        repository.allocate(move("k", id, 100_000))
        assertTrue(SavingRepository.progress(repository.observeGoals().first().single(), today).reached)
        assertTrue(repository.updateGoal(id, goal(target = 200_000, name = "Nhật Bản")))
        val after = repository.observeGoals().first().single()
        assertEquals("Nhật Bản", after.goal.name)
        assertEquals(100_000L, after.netDong)
        assertTrue(!SavingRepository.progress(after, today).reached)
    }

    // AC16: the total counts each goal's net once.
    @Test fun totalEarmarkedSumsGoals() = runBlocking {
        val a = repository.createGoal(goal())
        val b = repository.createGoal(goal(name = "Dự phòng"))
        repository.allocate(move("k1", a, 100_000))
        repository.allocate(move("k2", b, 250_000))
        assertEquals(350_000L, SavingRepository.totalEarmarked(repository.observeGoals().first()))
    }

    @Test fun deleteAllDataRemovesGoals() = runBlocking {
        val id = repository.createGoal(goal())
        val original = (repository.allocate(move("k", id, 10_000)) as MoveOutcome.Done).entryId
        repository.reverse(original, "r")
        LedgerRepository(db).deleteAllData()
        assertTrue(repository.observeGoals().first().isEmpty())
        assertTrue(db.savingDao().allEntries().isEmpty())
        assertEquals(11, db.categoryDao().getAll().size)
    }
}
