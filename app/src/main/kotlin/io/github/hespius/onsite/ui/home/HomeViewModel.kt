package io.github.hespius.onsite.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.hespius.onsite.domain.model.ProgressSnapshot
import io.github.hespius.onsite.domain.policy.GoalSchedule
import io.github.hespius.onsite.domain.port.input.CheckDetection
import io.github.hespius.onsite.domain.port.input.ConfigureOffice
import io.github.hespius.onsite.domain.port.input.ManageGoalRules
import io.github.hespius.onsite.domain.port.input.ObserveProgress
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/** What Home shows. [snapshot] is null until the first progress is published. */
data class HomeUiState(
    val snapshot: ProgressSnapshot? = null,
    val officeSet: Boolean = true,
    val canDetect: Boolean = true,
    val hasGoal: Boolean = true,
)

@HiltViewModel
class HomeViewModel
    @Inject
    constructor(
        observeProgress: ObserveProgress,
        configureOffice: ConfigureOffice,
        private val checkDetection: CheckDetection,
        manageGoalRules: ManageGoalRules,
        private val clock: Clock,
    ) : ViewModel() {
        val state: StateFlow<HomeUiState> =
            combine(
                observeProgress.current(),
                configureOffice.observe(),
                checkDetection.observe().map { it.canDetect }.onStart { emit(true) },
                manageGoalRules.observe(),
            ) { snapshot, office, canDetect, rules ->
                HomeUiState(
                    snapshot = snapshot,
                    officeSet = office != null,
                    canDetect = canDetect,
                    hasGoal = GoalSchedule(rules).ruleFor(LocalDate.now(clock)) != null,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), HomeUiState())

        /** Re-reads the detection health, e.g. when coming back from an Android settings screen. */
        fun onResume() {
            viewModelScope.launch { checkDetection.check() }
        }

        private companion object {
            const val STOP_TIMEOUT_MS = 5_000L
        }
    }
