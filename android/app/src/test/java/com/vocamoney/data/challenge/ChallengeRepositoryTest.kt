package com.vocamoney.data.challenge

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vocamoney.data.ledger.LedgerRepository
import com.vocamoney.data.local.SeedCallback
import com.vocamoney.data.local.VocaMoneyDatabase
import com.vocamoney.data.saving.MoveRequest
import com.vocamoney.data.saving.SavingRepository
import com.vocamoney.domain.challenge.ChallengeSnapshot
import com.vocamoney.domain.challenge.ChallengeTemplate
import com.vocamoney.domain.challenge.DayState
import com.vocamoney.domain.challenge.EnrollmentLifecycle
import com.vocamoney.domain.model.AmountVnd
import com.vocamoney.domain.saving.GoalPriority
import com.vocamoney.domain.saving.SavingEntryKind
import com.vocamoney.domain.saving.SavingRejection
import com.vocamoney.domain.saving.ValidGoal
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
import java.time.LocalDate
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class ChallengeRepositoryTest {
    private lateinit var db: VocaMoneyDatabase
    private lateinit var challenges: ChallengeRepository
    private lateinit var saving: SavingRepository
    private val zone = ZoneId.of("Asia/Ho_Chi_Minh")
    private val start = LocalDate.of(2026, 12, 3)
    private var today = start
    private val clock = { today.atTime(10, 0).atZone(zone).toInstant().toEpochMilli() }
    private var ids = 0

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, VocaMoneyDatabase::class.java)
            .addCallback(SeedCallback)
            .build()
        challenges = ChallengeRepository(db, zone, clock = clock, newId = { "c-${++ids}" })
        saving = SavingRepository(db, zone, clock = clock, newId = { "s-${++ids}" })
    }

    @After fun tearDown() = db.close()

    private fun view(id: String) = runBlocking { challenges.observeEnrollments().first().single { it.id == id } }

    private fun joined(result: EnrollResult) = (result as EnrollResult.Joined).id

    @Test fun oneOpenEnrolmentPerTemplate() = runBlocking {
        val id = joined(challenges.enroll(ChallengeTemplate.NO_SPEND))
        assertEquals(EnrollResult.Refused(EnrollError.ALREADY_JOINED), challenges.enroll(ChallengeTemplate.NO_SPEND))
        // A different template may run at the same time.
        assertTrue(challenges.enroll(ChallengeTemplate.SAVE_DAILY, dailyTargetDong = 30_000) is EnrollResult.Joined)
        assertTrue(challenges.quit(id))
        assertTrue(challenges.enroll(ChallengeTemplate.NO_SPEND) is EnrollResult.Joined)
    }

    @Test fun invalidInputsAreRefused() = runBlocking {
        assertEquals(EnrollResult.Refused(EnrollError.INVALID_TARGET), challenges.enroll(ChallengeTemplate.SAVE_DAILY, dailyTargetDong = 0))
        assertEquals(EnrollResult.Refused(EnrollError.NO_CATEGORY), challenges.enroll(ChallengeTemplate.CATEGORY_CAP, capDong = 500_000))
        val goalId = saving.createGoal(ValidGoal("Quỹ", AmountVnd.of(1_000_000)!!, null, GoalPriority.NORMAL, "WALLET"))
        saving.pause(goalId)
        assertEquals(
            EnrollResult.Refused(EnrollError.GOAL_NOT_ACTIVE),
            challenges.enroll(ChallengeTemplate.SAVE_DAILY, dailyTargetDong = 30_000, goalId = goalId),
        )
    }

    @Test fun saveDailyCountsAllocationsAndKeepsTheLedgerUntouched() = runBlocking {
        val goalId = saving.createGoal(ValidGoal("Quỹ", AmountVnd.of(1_000_000)!!, null, GoalPriority.NORMAL, "WALLET"))
        val id = joined(challenges.enroll(ChallengeTemplate.SAVE_DAILY, dailyTargetDong = 30_000, goalId = goalId))
        assertEquals(start.plusDays(29), view(id).snapshot.plannedEnd)
        saving.allocate(MoveRequest("k1", goalId, SavingEntryKind.ALLOCATE, 30_000, today, null))
        today = start.plusDays(1)
        challenges.reevaluateAll()
        val first = view(id).evaluation.days.first { it.date == start }
        assertEquals(DayState.MET, first.state)
        assertEquals(1, view(id).evaluation.currentStreak)
        assertTrue(db.ledgerDao().observeConfirmed().first().isEmpty())
    }

    @Test fun pauseStartsTomorrowAndExtendsTheEnd() = runBlocking {
        val id = joined(challenges.enroll(ChallengeTemplate.NO_SPEND))
        val plannedEnd = view(id).snapshot.plannedEnd
        assertTrue(challenges.pause(id))
        assertFalse(challenges.pause(id))
        today = start.plusDays(3) // paused on days +1 and +2
        assertTrue(challenges.resume(id))
        val v = view(id)
        assertEquals(plannedEnd.plusDays(2), v.evaluation.effectiveEnd)
        assertEquals(DayState.PAUSED, v.evaluation.days.first { it.date == start.plusDays(1) }.state)
        assertEquals(plannedEnd.plusDays(2).toString(), db.challengeDao().getEnrollment(id)!!.endLocal)
    }

    @Test fun resumeOnTheSameDayDropsTheEmptyPause() = runBlocking {
        val id = joined(challenges.enroll(ChallengeTemplate.NO_SPEND))
        assertTrue(challenges.pause(id))
        assertTrue(challenges.resume(id))
        assertTrue(db.challengeDao().pauses(id).isEmpty())
        assertEquals(view(id).snapshot.plannedEnd, view(id).evaluation.effectiveEnd)
    }

    @Test fun attestOnlyClosedDaysAndQuitKeepsHistory() = runBlocking {
        val id = joined(challenges.enroll(ChallengeTemplate.NO_SPEND))
        assertFalse(challenges.attest(id, start)) // today is not closed yet
        today = start.plusDays(1)
        assertTrue(challenges.attest(id, start))
        assertTrue(view(id).evaluation.days.first { it.date == start }.attested)
        assertTrue(challenges.quit(id))
        assertFalse(challenges.attest(id, start, value = false))
        assertEquals(EnrollmentLifecycle.QUIT, view(id).evaluation.lifecycle)
        assertTrue(db.challengeDao().days(id).isNotEmpty())
    }

    @Test fun deleteAllDataRemovesChallenges() = runBlocking {
        val goalId = saving.createGoal(ValidGoal("Quỹ", AmountVnd.of(1_000_000)!!, null, GoalPriority.NORMAL, "WALLET"))
        joined(challenges.enroll(ChallengeTemplate.SAVE_DAILY, dailyTargetDong = 30_000, goalId = goalId))
        // A goal with no entries is still kept while a challenge points at it.
        assertEquals(SavingRejection.DELETE_HAS_ENTRIES, saving.delete(goalId))
        LedgerRepository(db, clock).deleteAllData()
        assertTrue(db.challengeDao().allEnrollments().isEmpty())
        assertTrue(db.savingDao().observeGoals().first().isEmpty())
    }

    @Test fun snapshotRoundTrips() {
        val s = ChallengeSnapshot(
            templateCode = "CATEGORY_CAP", templateVersion = 1, durationDays = 14, capDong = 500_000,
            categoryIds = listOf("FOOD_COFFEE", "FOOD_DINING"), zoneId = zone.id, start = start, plannedEnd = start.plusDays(13),
        )
        assertEquals(s, ChallengeRepository.decode(ChallengeRepository.encode(s)))
    }
}
