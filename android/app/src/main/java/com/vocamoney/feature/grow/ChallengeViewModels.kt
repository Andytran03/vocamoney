package com.vocamoney.feature.grow

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.vocamoney.VocaMoneyApp
import com.vocamoney.data.challenge.ChallengeRepository
import com.vocamoney.data.challenge.EnrollError
import com.vocamoney.data.challenge.EnrollResult
import com.vocamoney.data.saving.SavingRepository
import com.vocamoney.domain.challenge.ChallengeTemplate
import com.vocamoney.domain.challenge.RuleType
import com.vocamoney.domain.saving.GoalLifecycle
import com.vocamoney.domain.saving.GoalRules
import com.vocamoney.domain.saving.SavingGoal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Review screen before joining: exact dates and editable rules (spec §4 "Snapshot"). */
data class JoinState(
    val template: ChallengeTemplate,
    val today: LocalDate,
    val targetText: String = ChallengeTemplate.DEFAULT_DAILY_TARGET.toString(),
    val capText: String = "",
    val capCategory: String? = ChallengeTemplate.DEFAULT_CAP_CATEGORY,
    val excluded: Set<String> = ChallengeTemplate.DEFAULT_NO_SPEND_EXCLUSIONS.toSet(),
    val goalId: String? = null,
    /** Goals that can be linked: active only (a paused goal blocks joining). */
    val goals: List<SavingGoal> = emptyList(),
    val busy: Boolean = false,
    val error: EnrollError? = null,
    val failed: Boolean = false,
    val joinedId: String? = null,
) {
    val end: LocalDate get() = today.plusDays(template.durationDays - 1L)
    val targetDong: Long? get() = GoalRules.parseAmount(targetText)?.dong
    val capDong: Long? get() = GoalRules.parseAmount(capText)?.dong
    val canJoin: Boolean
        get() = !busy && when (template.ruleType) {
            RuleType.DAILY_ALLOCATION -> targetDong != null
            RuleType.CATEGORY_SPEND_LIMIT -> capDong != null && capCategory != null
            RuleType.NO_DISCRETIONARY_SPEND -> true
        }
}

class JoinChallengeViewModel(
    private val challenges: ChallengeRepository,
    private val saving: SavingRepository,
    template: ChallengeTemplate,
) : ViewModel() {
    private val _state = MutableStateFlow(JoinState(template = template, today = challenges.today()))
    val state: StateFlow<JoinState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val goals = saving.observeGoals().first().map { it.goal }.filter { it.lifecycle == GoalLifecycle.ACTIVE }
            _state.update { it.copy(goals = goals) }
        }
    }

    fun onChange(transform: (JoinState) -> JoinState) = _state.update { if (it.busy) it else transform(it).copy(error = null, failed = false) }

    fun onJoin() {
        val s = _state.value
        if (!s.canJoin) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val result = try {
                challenges.enroll(
                    s.template,
                    dailyTargetDong = s.targetDong,
                    capDong = s.capDong,
                    categoryIds = listOfNotNull(s.capCategory),
                    excludedCategoryIds = s.excluded.toList(),
                    goalId = s.goalId,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            _state.update {
                when (result) {
                    is EnrollResult.Joined -> it.copy(busy = false, joinedId = result.id)
                    is EnrollResult.Refused -> it.copy(busy = false, error = result.error)
                    null -> it.copy(busy = false, failed = true)
                }
            }
        }
    }

    companion object {
        fun factory(app: VocaMoneyApp, template: ChallengeTemplate): ViewModelProvider.Factory = viewModelFactory {
            initializer { JoinChallengeViewModel(app.challengeRepository, app.savingRepository, template) }
        }
    }
}

/** Actions on one enrolment. The screen reads the live evaluation from the repository's flow. */
class ChallengeActionsViewModel(private val challenges: ChallengeRepository, private val id: String) : ViewModel() {
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    private val _failed = MutableStateFlow(false)
    val failed: StateFlow<Boolean> = _failed.asStateFlow()

    fun today(): LocalDate = challenges.today()

    fun attest(date: LocalDate, value: Boolean) = run { challenges.attest(id, date, value) }
    fun pause() = run { challenges.pause(id) }
    fun resume() = run { challenges.resume(id) }
    fun quit() = run { challenges.quit(id) }
    fun unlinkGoal() = run { challenges.unlinkGoal(id) }

    private fun run(action: suspend () -> Boolean) {
        if (_busy.value) return
        _busy.value = true
        _failed.value = false
        viewModelScope.launch {
            val ok = try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            }
            _failed.value = !ok
            _busy.value = false
        }
    }

    companion object {
        fun factory(app: VocaMoneyApp, id: String): ViewModelProvider.Factory = viewModelFactory {
            initializer { ChallengeActionsViewModel(app.challengeRepository, id) }
        }
    }
}

