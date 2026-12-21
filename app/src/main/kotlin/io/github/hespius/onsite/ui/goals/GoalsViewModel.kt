package io.github.hespius.onsite.ui.goals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.hespius.onsite.domain.model.Cadence
import io.github.hespius.onsite.domain.model.GoalRule
import io.github.hespius.onsite.domain.policy.GoalSchedule
import io.github.hespius.onsite.domain.port.input.ManageGoalRules
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/** The goal being composed in the add sheet. [maxTarget] follows the cadence. */
data class GoalDraft(
    val cadence: Cadence,
    val target: Int,
    val effectiveFrom: LocalDate,
    val maxTarget: Int,
)

data class GoalsUiState(
    val rules: List<GoalRule> = emptyList(),
    val inForceId: Long? = null,
    val draft: GoalDraft? = null,
    val pendingRemoval: GoalRule? = null,
)

/** Actions of the Goals screen. Every action defaults to a no-op so tests and previews stay short. */
data class GoalsCallbacks(
    val onAdd: () -> Unit = {},
    val onCadence: (Cadence) -> Unit = {},
    val onIncrement: () -> Unit = {},
    val onDecrement: () -> Unit = {},
    val onStartChange: (LocalDate) -> Unit = {},
    val onConfirmAdd: () -> Unit = {},
    val onDismissAdd: () -> Unit = {},
    val onRequestRemove: (Long) -> Unit = {},
    val onConfirmRemove: () -> Unit = {},
    val onCancelRemove: () -> Unit = {},
)

@HiltViewModel
class GoalsViewModel
    @Inject
    constructor(
        private val manageGoalRules: ManageGoalRules,
        private val clock: Clock,
    ) : ViewModel() {
        private val draft = MutableStateFlow<GoalDraft?>(null)
        private val pendingRemovalId = MutableStateFlow<Long?>(null)

        val state: StateFlow<GoalsUiState> =
            combine(manageGoalRules.observe(), draft, pendingRemovalId) { rules, draft, pendingId ->
                GoalsUiState(
                    rules = rules.sortedByDescending { it.effectiveFrom },
                    inForceId = GoalSchedule(rules).ruleFor(LocalDate.now(clock))?.id,
                    draft = draft,
                    pendingRemoval = rules.firstOrNull { it.id == pendingId },
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), GoalsUiState())

        fun startAdding() {
            draft.value =
                GoalDraft(
                    cadence = Cadence.MONTHLY,
                    target = DEFAULT_MONTHLY_TARGET,
                    effectiveFrom = LocalDate.now(clock).withDayOfMonth(1),
                    maxTarget = GoalRule.MAX_PER_MONTH,
                )
        }

        fun dismissAdding() {
            draft.value = null
        }

        fun selectCadence(cadence: Cadence) {
            draft.update { current ->
                current?.let {
                    val max = maxFor(cadence)
                    it.copy(cadence = cadence, maxTarget = max, target = it.target.coerceAtMost(max))
                }
            }
        }

        fun increment() {
            draft.update { it?.copy(target = (it.target + 1).coerceAtMost(it.maxTarget)) }
        }

        fun decrement() {
            draft.update { it?.copy(target = (it.target - 1).coerceAtLeast(1)) }
        }

        fun setStart(date: LocalDate) {
            draft.update { it?.copy(effectiveFrom = date) }
        }

        fun confirmAdd() {
            val current = draft.value ?: return
            draft.value = null
            viewModelScope.launch { manageGoalRules.add(current.effectiveFrom, current.target, current.cadence) }
        }

        fun requestRemove(id: Long) {
            pendingRemovalId.value = id
        }

        fun confirmRemove() {
            val id = pendingRemovalId.value ?: return
            pendingRemovalId.value = null
            viewModelScope.launch { manageGoalRules.remove(id) }
        }

        fun cancelRemove() {
            pendingRemovalId.value = null
        }

        private fun maxFor(cadence: Cadence) = if (cadence == Cadence.MONTHLY) GoalRule.MAX_PER_MONTH else GoalRule.MAX_PER_WEEK

        private companion object {
            const val DEFAULT_MONTHLY_TARGET = 8
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
